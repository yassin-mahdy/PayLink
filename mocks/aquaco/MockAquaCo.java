import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mock AquaCo (water bills). SOAP-style XML over HTTP, answers in 2 to 4 seconds.
 * The contract is provisional until checked against the project brief (AMB-17).
 *
 * MODE: success (2 to 4 s) | fast (no wait) | fail (rejects with INVALID_ACCOUNT) | delay (12 s)
 * A payment above the bill amount (120.00) is always rejected with OVERPAYMENT.
 */
public class MockAquaCo {

    static final String MODE = System.getenv().getOrDefault("MODE", "success");
    static final BigDecimal BILL_AMOUNT = new BigDecimal("120.00");
    static final Map<String, String> PAYMENTS = new ConcurrentHashMap<>();

    static final Pattern REFERENCE = Pattern.compile("<reference>([A-Za-z0-9-]+)</reference>");
    static final Pattern AMOUNT = Pattern.compile("<amount>([0-9.]+)</amount>");

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "9002"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/aquaco/soap", MockAquaCo::soap);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Mock AquaCo on port " + port + ", mode=" + MODE);
    }

    static void soap(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            reply(exchange, 405, "<Fault>method not allowed</Fault>");
            return;
        }
        String action = exchange.getRequestHeaders().getFirst("SOAPAction");
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        waitLikeAquaCo();
        switch (action == null ? "" : action) {
            case "BillInquiry" -> reply(exchange, 200,
                    "<BillInquiryResponse><Amount>" + BILL_AMOUNT.toPlainString() + "</Amount></BillInquiryResponse>");
            case "PayBill" -> pay(exchange, body);
            case "GetPaymentStatus" -> status(exchange, body);
            default -> reply(exchange, 400, "<Fault>unknown action</Fault>");
        }
    }

    static void pay(HttpExchange exchange, String body) throws IOException {
        Matcher reference = REFERENCE.matcher(body);
        Matcher amount = AMOUNT.matcher(body);
        if (!reference.find() || !amount.find()) {
            reply(exchange, 400, "<Fault>missing reference or amount</Fault>");
            return;
        }
        // The same reference is never processed twice.
        String result = PAYMENTS.computeIfAbsent(reference.group(1), key -> decide(new BigDecimal(amount.group(1))));
        reply(exchange, 200, payResponse(result));
    }

    static String decide(BigDecimal amount) {
        if (amount.compareTo(BILL_AMOUNT) > 0) {
            return "REJECTED:OVERPAYMENT";
        }
        return MODE.equals("fail") ? "REJECTED:INVALID_ACCOUNT" : "OK";
    }

    static void status(HttpExchange exchange, String body) throws IOException {
        Matcher reference = REFERENCE.matcher(body);
        String result = reference.find() ? PAYMENTS.get(reference.group(1)) : null;
        if (result == null) {
            reply(exchange, 200, "<GetPaymentStatusResponse><Status>NOT_FOUND</Status></GetPaymentStatusResponse>");
            return;
        }
        reply(exchange, 200, payResponse(result));
    }

    static String payResponse(String result) {
        if (result.startsWith("REJECTED:")) {
            return "<PayBillResponse><Status>REJECTED</Status><ErrorCode>"
                    + result.substring("REJECTED:".length()) + "</ErrorCode></PayBillResponse>";
        }
        return "<PayBillResponse><Status>OK</Status></PayBillResponse>";
    }

    static void waitLikeAquaCo() {
        long millis = switch (MODE) {
            case "fast" -> 0;
            case "delay" -> 12_000;
            default -> ThreadLocalRandom.current().nextLong(2_000, 4_001);
        };
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void reply(HttpExchange exchange, int code, String xml) throws IOException {
        String envelope = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soapenv:Body>" + xml + "</soapenv:Body></soapenv:Envelope>";
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
