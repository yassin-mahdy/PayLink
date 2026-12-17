import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mock ElectroCo API v2: amounts in piasters, new field names, signed requests.
 * The contract is provisional (the brief only gives the three changes).
 *
 * Signature: HMAC-SHA256 (hex) over method, path, timestamp and body joined with new lines,
 * sent in X-Signature, with the timestamp (epoch seconds) in X-Timestamp.
 * SECRET: shared secret (default dev-secret). MODE: success | fail | delay (12 s)
 */
public class MockElectroCoV2 {

    static final String MODE = System.getenv().getOrDefault("MODE", "success");
    static final String SECRET = System.getenv().getOrDefault("SECRET", "dev-secret");
    static final Map<String, String> PAYMENTS = new ConcurrentHashMap<>();
    static final Pattern PAYMENT_ID = Pattern.compile("\"paymentId\"\\s*:\\s*\"([A-Za-z0-9-]+)\"");

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "9001"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/v2/bills/", exchange -> handle(exchange, MockElectroCoV2::bill));
        server.createContext("/api/v2/payments", exchange -> handle(exchange, MockElectroCoV2::payments));
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Mock ElectroCo v2 on port " + port + ", mode=" + MODE);
    }

    interface Route {
        void run(HttpExchange exchange, String body) throws IOException;
    }

    static void handle(HttpExchange exchange, Route route) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String timestamp = exchange.getRequestHeaders().getFirst("X-Timestamp");
        String signature = exchange.getRequestHeaders().getFirst("X-Signature");
        String expected = timestamp == null ? null : sign(exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(), timestamp, body);
        if (signature == null || !signature.equals(expected)) {
            reply(exchange, 401, "{\"error\":\"invalid signature\"}");
            return;
        }
        route.run(exchange, body);
    }

    static void bill(HttpExchange exchange, String body) throws IOException {
        String meter = lastSegment(exchange);
        // 350.00 EGP, sent as 35000 piasters
        reply(exchange, 200, "{\"meterNo\":\"" + meter.replaceAll("[^0-9]", "") + "\",\"amountDue\":35000}");
    }

    static void payments(HttpExchange exchange, String body) throws IOException {
        if (exchange.getRequestMethod().equals("GET")) {
            String state = PAYMENTS.get(lastSegment(exchange));
            reply(exchange, state == null ? 404 : 200, state(state == null ? "UNKNOWN" : state));
            return;
        }
        Matcher id = PAYMENT_ID.matcher(body);
        if (!id.find()) {
            reply(exchange, 400, state("REJECTED"));
            return;
        }
        // The same paymentId is never processed twice.
        String state = PAYMENTS.computeIfAbsent(id.group(1), key -> MODE.equals("fail") ? "REJECTED" : "PAID");
        if (MODE.equals("delay")) {
            sleep(12_000);
        }
        reply(exchange, 200, state(state));
    }

    static String sign(String method, String path, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String text = method + "\n" + path + "\n" + timestamp + "\n" + body;
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String state(String state) {
        return "{\"state\":\"" + state + "\"}";
    }

    static String lastSegment(HttpExchange exchange) {
        String path = exchange.getRequestURI().getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void reply(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(code, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
