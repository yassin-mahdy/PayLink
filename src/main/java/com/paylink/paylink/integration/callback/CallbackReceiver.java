package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.api.BillerOutcome;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Receives a biller callback (hard case 6).
 * It checks the signature, checks the fields, drops a repeated event, and passes one result to Payments.
 * It never touches a payment or a wallet.
 *
 * The signature covers every field of the callback. Each field is written as length:value, so text
 * cannot be moved from one field to the next without changing the signature.
 * The format is our own mock contract: the Student Brief does not define it (AMB-16).
 *
 * An event is taken before Payments sees it, and marked processed only after Payments accepted it.
 * If Payments refuses, the event is released so the biller can send it again.
 */
public class CallbackReceiver {

    static final String DEFAULT_BILLER_CODE = "TOPUPNET";

    private final String billerCode;
    private final byte[] secret;
    private final PaymentOutcomeSink sink;
    private final CallbackEventStore events;

    public CallbackReceiver(String secret, PaymentOutcomeSink sink) {
        this(secret, sink, new InMemoryCallbackEventStore());
    }

    public CallbackReceiver(String secret, PaymentOutcomeSink sink, CallbackEventStore events) {
        this(DEFAULT_BILLER_CODE, secret, sink, events);
    }

    public CallbackReceiver(String billerCode, String secret, PaymentOutcomeSink sink, CallbackEventStore events) {
        this.billerCode = billerCode;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.sink = sink;
        this.events = events;
    }

    public CallbackResult handle(CallbackRequest request) {
        if (request.signature() == null || !validSignature(request)) {
            return CallbackResult.REJECTED;
        }
        BillerOutcome outcome = toOutcome(request.status());
        if (isBlank(request.paymentReference()) || isBlank(request.externalEventId()) || outcome == null) {
            return CallbackResult.INVALID;
        }
        String reservationToken = events.tryReserve(billerCode, request.externalEventId(), request.paymentReference())
                .orElse(null);
        if (reservationToken == null) {
            return CallbackResult.DUPLICATE;
        }
        try {
            sink.accept(new PaymentOutcome(
                    request.paymentReference(),
                    outcome,
                    request.billerTransactionReference(),
                    request.errorCode(),
                    request.message(),
                    PaymentOutcome.Source.CALLBACK,
                    request.externalEventId()));
        } catch (RuntimeException e) {
            events.release(billerCode, request.externalEventId(), reservationToken);
            throw e;
        }
        // If this fails after Payments took the result, the reservation times out and the biller's
        // retry reaches Payments again. Payments must ignore an externalEventId it already handled.
        events.markProcessed(billerCode, request.externalEventId(), reservationToken);
        return CallbackResult.ACCEPTED;
    }

    /** Signs every field of the request. The signature field itself is ignored. */
    public String sign(CallbackRequest request) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical(request).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String canonical(CallbackRequest request) {
        StringBuilder text = new StringBuilder();
        for (String field : new String[] {
                request.paymentReference(),
                request.externalEventId(),
                request.status(),
                request.billerTransactionReference(),
                request.errorCode(),
                request.message()}) {
            if (field == null) {
                text.append("-;");
            } else {
                text.append(field.length()).append(':').append(field).append(';');
            }
        }
        return text.toString();
    }

    private boolean validSignature(CallbackRequest request) {
        return MessageDigest.isEqual(
                sign(request).getBytes(StandardCharsets.UTF_8),
                request.signature().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Only the four known statuses are accepted. Anything else is null, never guessed. */
    private static BillerOutcome toOutcome(String status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case "SUCCESS" -> BillerOutcome.SUCCESS;
            case "FAILED" -> BillerOutcome.FAILED;
            case "PENDING" -> BillerOutcome.PENDING;
            case "UNKNOWN" -> BillerOutcome.UNKNOWN;
            default -> null;
        };
    }
}
