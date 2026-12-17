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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * ElectroCo API v2 (change request): amounts in piasters, new field names, signed requests.
 * The v2 contract is provisional: the brief only says that field names change, amounts move
 * from pounds to piasters and every request must be signed.
 */
class ElectroCoV2AdapterTest {

    private static final String SECRET = "test-secret";
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    /** What the fake ElectroCo saw in the last request. */
    private record Seen(String method, String path, String timestamp, String signature, String body) {
    }

    private final AtomicInteger postRequests = new AtomicInteger();
    private final AtomicReference<Seen> seen = new AtomicReference<>();
    private HttpServer server;
    private ElectroCoV2Adapter adapter;

    @BeforeEach
    void startFakeElectroCo() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        adapter = new ElectroCoV2Adapter(baseUrl, SECRET, Duration.ofMillis(300),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void stopFakeElectroCo() {
        server.stop(0);
    }

    @Test
    void payIsSentInPiastersNotPounds() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 0);

        adapter.pay(paymentRequest());

        assertTrue(seen.get().body().contains("\"amountPiasters\":35000"));
    }

    @Test
    void inquireConvertsPiastersBackToPounds() {
        answer("/api/v2/bills/", 200, "{\"meterNo\":\"12345\",\"amountDue\":35000}", 0);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("ELECTROCO", "ELECTRICITY", "12345", Map.of()));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(new BigDecimal("350.00"), result.amountDue());
    }

    @Test
    void everyRequestIsSignedWithTheSecret() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 0);

        adapter.pay(paymentRequest());

        Seen request = seen.get();
        assertEquals(String.valueOf(NOW.getEpochSecond()), request.timestamp());
        String expected = sign(request.method(), request.path(), request.timestamp(), request.body());
        assertEquals(expected, request.signature());
    }

    @Test
    void aReadRequestIsSignedToo() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 0);

        adapter.checkPaymentStatus(new BillerStatusRequest("PAY-1", "ELECTROCO", null));

        Seen request = seen.get();
        assertEquals(sign("GET", "/api/v2/payments/PAY-1", request.timestamp(), ""), request.signature());
    }

    @Test
    void payReturnsSuccessWhenElectroCoSaysPaid() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 0);

        assertEquals(BillerOutcome.SUCCESS, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsFailedWhenElectroCoRejects() {
        answer("/api/v2/payments", 200, "{\"state\":\"REJECTED\"}", 0);

        assertEquals(BillerOutcome.FAILED, adapter.pay(paymentRequest()).outcome());
    }

    @Test
    void payReturnsFailedWhenTheSignatureIsRefused() {
        answer("/api/v2/payments", 401, "{\"error\":\"bad signature\"}", 0);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.FAILED, result.outcome());
        assertEquals("INVALID_SIGNATURE", result.errorCode());
    }

    @Test
    void payReturnsUnknownOnTimeoutAndNeverSendsTheChargeTwice() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 1500);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TIMEOUT", result.errorCode());
        assertEquals(1, postRequests.get());
    }

    @Test
    void checkPaymentStatusNeverCharges() {
        answer("/api/v2/payments", 200, "{\"state\":\"PAID\"}", 0);

        BillerPaymentResult result = adapter.checkPaymentStatus(
                new BillerStatusRequest("PAY-1", "ELECTROCO", null));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(0, postRequests.get());
    }

    @Test
    void theAdapterKeepsTheElectroCoBillerCode() {
        assertEquals("ELECTROCO", adapter.billerCode());
    }

    private BillerPaymentRequest paymentRequest() {
        return new BillerPaymentRequest(
                "PAY-1", "ELECTROCO", "ELECTRICITY", "12345", new BigDecimal("350.00"), Map.of());
    }

    private void answer(String path, int statusCode, String json, long delayMillis) {
        server.createContext(path, exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            seen.set(new Seen(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("X-Timestamp"),
                    exchange.getRequestHeaders().getFirst("X-Signature"),
                    body));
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

    /** The signature rule of the contract: HMAC-SHA256 over method, path, timestamp and body. */
    private static String sign(String method, String path, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String text = method + "\n" + path + "\n" + timestamp + "\n" + body;
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
