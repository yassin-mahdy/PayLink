package com.paylink.paylink.integration.adapter;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter for TopUpNet mobile top-ups. TopUpNet first answers "accepted", and the final result
 * arrives later by callback (US-14, US-15.3). So an accepted payment is PENDING here, not SUCCESS.
 *
 * The endpoints and fields are a provisional contract, not taken from the project brief, and
 * must be checked against it. Callback handling is not part of this class.
 */
public class TopUpNetAdapter implements BillerAdapter {

    public static final String BILLER_CODE = "TOPUPNET";
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    private static final Pattern STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([A-Z]+)\"");

    private final HttpClient client;
    private final String baseUrl;
    private final Duration timeout;

    public TopUpNetAdapter(String baseUrl) {
        this(baseUrl, DEFAULT_TIMEOUT);
    }

    TopUpNetAdapter(String baseUrl, Duration timeout) {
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

    /** TopUpNet has no inquiry in our contract, so nothing is sent. */
    @Override
    public BillerInquiryResult inquire(BillerInquiryRequest request) {
        return new BillerInquiryResult(
                BillerOutcome.FAILED, null, "INQUIRY_NOT_SUPPORTED", "TopUpNet has no inquiry");
    }

    /** Sends the top-up once. If TopUpNet does not answer, the result is UNKNOWN and nothing is resent. */
    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        String body = "{\"reference\":\"" + escape(request.paymentReference()) + "\","
                + "\"phoneNumber\":\"" + escape(request.customerAccount()) + "\","
                + "\"amount\":\"" + request.amount().toPlainString() + "\"}";
        HttpRequest http = newRequest("/api/v1/topups")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return toPaymentResult(call(http));
    }

    /** Only reads. It never sends a top-up. */
    @Override
    public BillerPaymentResult checkPaymentStatus(BillerStatusRequest request) {
        return toPaymentResult(call(newRequest("/api/v1/topups/" + request.paymentReference()).GET().build()));
    }

    private BillerPaymentResult toPaymentResult(Reply reply) {
        if (!reply.answered()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, reply.error(), "TopUpNet did not answer");
        }
        Matcher status = STATUS.matcher(reply.body());
        if (!status.find()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "BAD_RESPONSE", "TopUpNet returned no status");
        }
        return new BillerPaymentResult(outcomeOf(status.group(1)), null, null, null);
    }

    private static BillerOutcome outcomeOf(String status) {
        return switch (status) {
            case "SUCCESS" -> BillerOutcome.SUCCESS;
            case "FAILED", "REJECTED" -> BillerOutcome.FAILED;
            case "ACCEPTED", "PENDING" -> BillerOutcome.PENDING;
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

    /** What came back from TopUpNet. error is set when no answer arrived at all. */
    private record Reply(int statusCode, String body, String error) {

        boolean answered() {
            return error == null;
        }
    }
}
