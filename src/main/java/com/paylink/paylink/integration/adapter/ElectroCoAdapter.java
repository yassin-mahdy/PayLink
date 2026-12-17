package com.paylink.paylink.integration.adapter;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter for ElectroCo. The endpoints and fields follow the provisional contract of the mock
 * server, and must be checked against the project brief.
 */
public class ElectroCoAdapter implements BillerAdapter {

    public static final String BILLER_CODE = "ELECTROCO";
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    private static final Pattern STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([A-Z]+)\"");
    private static final Pattern AMOUNT = Pattern.compile("\"amount\"\\s*:\\s*\"([0-9.]+)\"");

    private final HttpClient client;
    private final String baseUrl;
    private final Duration timeout;

    public ElectroCoAdapter(String baseUrl) {
        this(baseUrl, DEFAULT_TIMEOUT);
    }

    ElectroCoAdapter(String baseUrl, Duration timeout) {
        this.baseUrl = baseUrl;
        this.timeout = timeout;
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
        Reply reply = call(newRequest("/api/v1/bills/" + request.customerAccount()).GET().build());
        if (!reply.answered()) {
            return new BillerInquiryResult(BillerOutcome.UNKNOWN, null, reply.error(), "ElectroCo did not answer");
        }
        Matcher amount = AMOUNT.matcher(reply.body());
        if (reply.statusCode() == 200 && amount.find()) {
            return new BillerInquiryResult(BillerOutcome.SUCCESS, new BigDecimal(amount.group(1)), null, null);
        }
        return new BillerInquiryResult(BillerOutcome.FAILED, null, "BAD_RESPONSE", "ElectroCo returned no amount");
    }

    /** Sends the charge once. If the biller does not answer, the result is UNKNOWN and nothing is resent. */
    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        String body = "{\"reference\":\"" + escape(request.paymentReference()) + "\","
                + "\"meterNumber\":\"" + escape(request.customerAccount()) + "\","
                + "\"amount\":\"" + request.amount().toPlainString() + "\"}";
        HttpRequest http = newRequest("/api/v1/payments")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return toPaymentResult(call(http));
    }

    /** Only reads. It never sends a charge. */
    @Override
    public BillerPaymentResult checkPaymentStatus(BillerStatusRequest request) {
        return toPaymentResult(call(newRequest("/api/v1/payments/" + request.paymentReference()).GET().build()));
    }

    private BillerPaymentResult toPaymentResult(Reply reply) {
        if (!reply.answered()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, reply.error(), "ElectroCo did not answer");
        }
        Matcher status = STATUS.matcher(reply.body());
        if (!status.find()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "BAD_RESPONSE", "ElectroCo returned no status");
        }
        return new BillerPaymentResult(outcomeOf(status.group(1)), null, null, null);
    }

    private static BillerOutcome outcomeOf(String status) {
        return switch (status) {
            case "SUCCESS" -> BillerOutcome.SUCCESS;
            case "FAILED" -> BillerOutcome.FAILED;
            case "PENDING" -> BillerOutcome.PENDING;
            default -> BillerOutcome.UNKNOWN;
        };
    }

    private HttpRequest.Builder newRequest(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout);
    }

    private Reply call(HttpRequest request) {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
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
