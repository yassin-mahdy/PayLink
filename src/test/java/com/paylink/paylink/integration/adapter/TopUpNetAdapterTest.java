package com.paylink.paylink.integration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopUpNetAdapterTest {

    private final AtomicInteger postRequests = new AtomicInteger();
    private final CountDownLatch postReceived = new CountDownLatch(1);
    private HttpServer server;
    private TopUpNetAdapter adapter;

    @BeforeEach
    void startFakeTopUpNet() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        adapter = new TopUpNetAdapter(baseUrl, Duration.ofMillis(300));
    }

    @AfterEach
    void stopFakeTopUpNet() {
        server.stop(0);
    }

    @Test
    void payReturnsPendingWhenTopUpNetAccepts() {
        answer("/api/v1/topups", 200, "{\"status\":\"ACCEPTED\"}", 0);

        assertEquals(BillerOutcome.PENDING, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsFailedWhenTopUpNetRejects() {
        answer("/api/v1/topups", 200, "{\"status\":\"REJECTED\"}", 0);

        assertEquals(BillerOutcome.FAILED, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsUnknownOnTimeoutAndNeverSendsTheTopUpTwice() throws InterruptedException {
        answer("/api/v1/topups", 200, "{\"status\":\"ACCEPTED\"}", 1500);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertTrue(postReceived.await(5, TimeUnit.SECONDS), "fake server should receive the POST");
        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TIMEOUT", result.errorCode());
        assertEquals(1, postRequests.get());
    }

    @Test
    void checkPaymentStatusAsksTopUpNetWithoutSendingAgain() {
        answer("/api/v1/topups/", 200, "{\"status\":\"SUCCESS\"}", 0);

        BillerPaymentResult result = adapter.checkPaymentStatus(
                new BillerStatusRequest("PAY-2", "TOPUPNET", null));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(0, postRequests.get());
    }

    @Test
    void inquireIsNotSupportedAndSendsNothing() {
        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("TOPUPNET", "MOBILE", "01012345678", Map.of()));

        assertEquals(BillerOutcome.FAILED, result.outcome());
        assertEquals("INQUIRY_NOT_SUPPORTED", result.errorCode());
        assertEquals(0, postRequests.get());
    }

    private BillerPaymentRequest paymentRequest() {
        return new BillerPaymentRequest(
                "PAY-2", "TOPUPNET", "MOBILE", "01012345678", new BigDecimal("50.00"), Map.of());
    }

    private void answer(String path, int statusCode, String json, long delayMillis) {
        server.createContext(path, exchange -> {
            if (exchange.getRequestMethod().equals("POST")) {
                postRequests.incrementAndGet();
                postReceived.countDown();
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
