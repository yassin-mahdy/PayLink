package com.paylink.paylink.integration.callback;

import com.paylink.paylink.integration.api.BillerOutcome;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Receives a biller callback (hard case 6).
 * It checks the signature, drops a repeated event, and passes one result to Payments.
 * It never touches a payment or a wallet.
 *
 * The signature format is our own mock contract: the Student Brief does not define it (AMB-16).
 */
public class CallbackReceiver {

    private final byte[] secret;
    private final PaymentOutcomeSink sink;
    private final Set<String> seenEvents = ConcurrentHashMap.newKeySet();

    public CallbackReceiver(String secret, PaymentOutcomeSink sink) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.sink = sink;
    }

    public CallbackResult handle(CallbackRequest request) {
        if (request.signature() == null || !validSignature(request)) {
            return CallbackResult.REJECTED;
        }
        if (!seenEvents.add(request.externalEventId())) {
            return CallbackResult.DUPLICATE;
        }
        try {
            sink.accept(new PaymentOutcome(
                    request.paymentReference(),
                    toOutcome(request.status()),
                    request.billerTransactionReference(),
                    request.errorCode(),
                    request.message(),
                    PaymentOutcome.Source.CALLBACK,
                    request.externalEventId()));
        } catch (RuntimeException e) {
            seenEvents.remove(request.externalEventId());
            throw e;
        }
        return CallbackResult.ACCEPTED;
    }

    public String sign(String paymentReference, String externalEventId, String status) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            String text = paymentReference + "|" + externalEventId + "|" + status;
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean validSignature(CallbackRequest request) {
        String expected = sign(request.paymentReference(), request.externalEventId(), request.status());
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                request.signature().getBytes(StandardCharsets.UTF_8));
    }

    private static BillerOutcome toOutcome(String status) {
        if ("SUCCESS".equals(status)) {
            return BillerOutcome.SUCCESS;
        }
        if ("FAILED".equals(status)) {
            return BillerOutcome.FAILED;
        }
        return BillerOutcome.UNKNOWN;
    }
}
