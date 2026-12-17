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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AquaCoAdapterTest {

    private static final String SOAP_PATH = "/aquaco/soap";

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private String baseUrl;
    private AquaCoAdapter adapter;

    @BeforeEach
    void startFakeAquaCo() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        adapter = new AquaCoAdapter(baseUrl, Duration.ofMillis(300));
    }

    @AfterEach
    void stopFakeAquaCo() {
        server.stop(0);
    }

    @Test
    void payReturnsSuccessWhenAquaCoAccepts() {
        answer(envelope("<PayBillResponse><Status>OK</Status></PayBillResponse>"), 0);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(1, requests.size());
        String sent = requests.get(0);
        assertEquals(true, sent.contains("<PayBill>"));
        assertEquals(true, sent.contains("<reference>PAY-3</reference>"));
        assertEquals(true, sent.contains("<amount>120.50</amount>"));
    }

    @Test
    void payReturnsFailedWithAReadableReasonWhenAquaCoRejects() {
        answer(envelope("<PayBillResponse><Status>REJECTED</Status>"
                + "<ErrorCode>OVERPAYMENT</ErrorCode></PayBillResponse>"), 0);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.FAILED, result.outcome());
        assertEquals("OVERPAYMENT", result.errorCode());
        assertEquals("The payment is higher than the bill amount.", result.message());
    }

    @Test
    void payHandlesASlowAnswerWithoutTimingOut() {
        answer(envelope("<PayBillResponse><Status>OK</Status></PayBillResponse>"), 4000);

        BillerPaymentResult result = new AquaCoAdapter(baseUrl).pay(paymentRequest());

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
    }

    @Test
    void payReturnsUnknownOnTimeoutAndNeverSendsTheChargeTwice() {
        answer(envelope("<PayBillResponse><Status>OK</Status></PayBillResponse>"), 1500);

        BillerPaymentResult result = adapter.pay(paymentRequest());

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TIMEOUT", result.errorCode());
        assertEquals(1, chargeRequests());
    }

    @Test
    void checkPaymentStatusAsksAquaCoWithoutCharging() {
        answer(envelope("<GetPaymentStatusResponse><Status>OK</Status></GetPaymentStatusResponse>"), 0);

        BillerPaymentResult result = adapter.checkPaymentStatus(
                new BillerStatusRequest("PAY-3", "AQUACO", null));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(1, requests.size());
        assertEquals(0, chargeRequests());
    }

    @Test
    void inquireReturnsTheAmountDue() {
        answer(envelope("<BillInquiryResponse><Amount>120.50</Amount></BillInquiryResponse>"), 0);

        BillerInquiryResult result = adapter.inquire(
                new BillerInquiryRequest("AQUACO", "WATER", "W-1001", Map.of()));

        assertEquals(BillerOutcome.SUCCESS, result.outcome());
        assertEquals(new BigDecimal("120.50"), result.amountDue());
    }

    private int chargeRequests() {
        return (int) requests.stream().filter(body -> body.contains("<PayBill>")).count();
    }

    private BillerPaymentRequest paymentRequest() {
        return new BillerPaymentRequest(
                "PAY-3", "AQUACO", "WATER", "W-1001", new BigDecimal("120.50"), Map.of());
    }

    private static String envelope(String body) {
        return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soapenv:Body>" + body + "</soapenv:Body></soapenv:Envelope>";
    }

    private void answer(String xml, long delayMillis) {
        server.createContext(SOAP_PATH, exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            pause(delayMillis);
            byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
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
