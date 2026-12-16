package com.paylink.paylink.integration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ElectroCoAdapterTest {

    private final AtomicInteger postRequests = new AtomicInteger();
    private HttpServer server;
    private ElectroCoAdapter adapter;

    @BeforeEach
    void startFakeElectroCo() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        adapter = new ElectroCoAdapter(baseUrl, Duration.ofMillis(300));
    }

    @AfterEach
    void stopFakeElectroCo() {
        server.stop(0);
    }

    @Test
    void inquireReturnsTheAmountDue() {
        answer("/api/v1/bills/", 200, "{\"meterNumber\":\"12345\",\"amount\":\"350.00\"}", 0);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("ELECTROCO", "ELECTRICITY", "12345", Map.of()));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(new BigDecimal("350.00"), result.amountDue());
    }

    @Test
    void payReturnsSuccessWhenTheBillerAccepts() {
        answer("/api/v1/payments", 200, "{\"status\":\"SUCCESS\"}", 0);

        assertEquals(BillerOutcome.SUCCESS, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsFailedWhenTheBillerRejects() {
        answer("/api/v1/payments", 200, "{\"status\":\"FAILED\"}", 0);

        assertEquals(BillerOutcome.FAILED, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsUnknownOnTimeoutAndNeverSendsTheChargeTwice() {
        answer("/api/v1/payments", 200, "{\"status\":\"SUCCESS\"}", 1500);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TIMEOUT", result.errorCode());
        assertEquals(1, postRequests.get());
    }

    @Test
    void checkPaymentStatusAsksTheBillerWithoutChargingAgain() {
        answer("/api/v1/payments", 200, "{\"status\":\"SUCCESS\"}", 0);

        BillerPaymentResult result = adapter.checkPaymentStatus(
                new BillerStatusRequest("PAY-1", "ELECTROCO", null));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(0, postRequests.get());
    }

    @Test
    void checkPaymentStatusIsUnknownWhenTheBillerHasNoRecord() {
        answer("/api/v1/payments", 404, "{\"status\":\"UNKNOWN\"}", 0);

        BillerPaymentResult result = adapter.checkPaymentStatus(
                new BillerStatusRequest("PAY-1", "ELECTROCO", null));

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
    }

    @Test
    void inquireReturnsFailedWhenTheResponseHasNoAmount() {
        answer("/api/v1/bills/", 200, "{\"meterNumber\":\"12345\"}", 0);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("ELECTROCO", "ELECTRICITY", "12345", Map.of()));

        assertEquals(BillerOutcome.FAILED, result.outcome());
        assertEquals("BAD_RESPONSE", result.errorCode());
    }

    @Test
    void inquireReturnsFailedWhenTheBillerAnswersWithAnErrorStatus() {
        answer("/api/v1/bills/", 404, "{\"error\":\"not found\"}", 0);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("ELECTROCO", "ELECTRICITY", "99999", Map.of()));

        assertEquals(BillerOutcome.FAILED, result.outcome());
    }

    @Test
    void inquireReturnsUnknownWhenTheBillerDoesNotAnswerInTime() {
        answer("/api/v1/bills/", 200, "{\"meterNumber\":\"12345\",\"amount\":\"350.00\"}", 1500);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("ELECTROCO", "ELECTRICITY", "12345", Map.of()));

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TIMEOUT", result.errorCode());
    }

    private BillerPaymentRequest paymentRequest() {
        return new BillerPaymentRequest(
                "PAY-1", "ELECTROCO", "ELECTRICITY", "12345", new BigDecimal("350.00"), Map.of());
    }

    private void answer(String path, int statusCode, String json, long delayMillis) {
        server.createContext(path, exchange -> {
            if (exchange.getRequestMethod().equals("POST")) {
                postRequests.incrementAndGet();
            }
            pause(delayMillis);
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
