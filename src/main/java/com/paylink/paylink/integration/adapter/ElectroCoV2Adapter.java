package com.paylink.paylink.integration.adapter;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Adapter for ElectroCo API v2 (change request). Compared with v1: new field names, amounts in
 * piasters instead of pounds, and every request is signed. The rest of PayLink sees pounds and
 * the same BillerGateway contract, so only this class (and the bean that registers it) changes.
 *
 * The v2 shape and the signature rule are a provisional contract: the brief only says that field
 * names change, amounts move to piasters and every request must be signed. The signature is
 * HMAC-SHA256 (hex) over: method, path, timestamp and body, joined with new lines.
 */
public class ElectroCoV2Adapter implements BillerAdapter {

    public static final String BILLER_CODE = "ELECTROCO";
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    private static final Pattern STATE = Pattern.compile("\"state\"\\s*:\\s*\"([A-Z]+)\"");
    private static final Pattern AMOUNT_DUE = Pattern.compile("\"amountDue\"\\s*:\\s*([0-9]+)");

    private final HttpClient client;
    private final String baseUrl;
    private final String secret;
    private final Duration timeout;
    private final Clock clock;

    public ElectroCoV2Adapter(String baseUrl, String secret) {
        this(baseUrl, secret, DEFAULT_TIMEOUT, Clock.systemUTC());
    }

    ElectroCoV2Adapter(String baseUrl, String secret, Duration timeout, Clock clock) {
        this.baseUrl = baseUrl;
        this.secret = secret;
        this.timeout = timeout;
        this.clock = clock;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
    }

    @Override
    public String billerCode() {
        return BILLER_CODE;
    }

    @Override
    public BillerInquiryResult inquire(BillerInquiryRequest request) {
        Reply reply = call("GET", "/api/v2/bills/" + request.customerAccount(), "");
        if (!reply.answered()) {
            return new BillerInquiryResult(BillerOutcome.UNKNOWN, null, reply.error(), "ElectroCo did not answer");
        }
        Matcher amount = AMOUNT_DUE.matcher(reply.body());
        if (reply.statusCode() == 200 && amount.find()) {
            return new BillerInquiryResult(
                    BillerOutcome.SUCCESS, BigDecimal.valueOf(Long.parseLong(amount.group(1)), 2), null, null);
        }
        return new BillerInquiryResult(BillerOutcome.FAILED, null, "BAD_RESPONSE", "ElectroCo returned no amount");
    }

    /** Sends the charge once. If the biller does not answer, the result is UNKNOWN and nothing is resent. */
    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        String body = "{\"paymentId\":\"" + escape(request.paymentReference()) + "\","
                + "\"meterNo\":\"" + escape(request.customerAccount()) + "\","
                + "\"amountPiasters\":" + toPiasters(request.amount()) + "}";
        return toPaymentResult(call("POST", "/api/v2/payments", body));
    }

    /** Only reads. It never sends a charge. */
    @Override
    public BillerPaymentResult checkPaymentStatus(BillerStatusRequest request) {
        return toPaymentResult(call("GET", "/api/v2/payments/" + request.paymentReference(), ""));
    }

    /** Exact conversion. An amount with more than 2 decimals is a bug upstream, so it is refused. */
    static long toPiasters(BigDecimal pounds) {
        return pounds.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
    }

    private BillerPaymentResult toPaymentResult(Reply reply) {
        if (!reply.answered()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, reply.error(), "ElectroCo did not answer");
        }
        if (reply.statusCode() == 401) {
            // The request was refused before it was processed, so nothing was charged.
            return new BillerPaymentResult(BillerOutcome.FAILED, null, "INVALID_SIGNATURE", "ElectroCo refused the signature");
        }
        Matcher state = STATE.matcher(reply.body());
        if (!state.find()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "BAD_RESPONSE", "ElectroCo returned no state");
        }
        return new BillerPaymentResult(outcomeOf(state.group(1)), null, null, null);
    }

    private static BillerOutcome outcomeOf(String state) {
        return switch (state) {
            case "PAID" -> BillerOutcome.SUCCESS;
            case "REJECTED" -> BillerOutcome.FAILED;
            case "PENDING" -> BillerOutcome.PENDING;
            default -> BillerOutcome.UNKNOWN;
        };
    }

    private Reply call(String method, String path, String body) {
        String timestamp = String.valueOf(clock.instant().getEpochSecond());
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("X-Timestamp", timestamp)
                .header("X-Signature", sign(method, path, timestamp, body));
        if (method.equals("POST")) {
            builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.GET();
        }
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(), response.body(), null);
        } catch (HttpTimeoutException e) {
            return new Reply(0, "", "TIMEOUT");
        } catch (IOException e) {
            return new Reply(0, "", "CONNECTION_ERROR");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Reply(0, "", "INTERRUPTED");
        }
    }

    private String sign(String method, String path, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String text = method + "\n" + path + "\n" + timestamp + "\n" + body;
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign the request", e);
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** What came back from ElectroCo. error is set when no answer arrived at all. */
    private record Reply(int statusCode, String body, String error) {

        boolean answered() {
            return error == null;
        }
    }
}
