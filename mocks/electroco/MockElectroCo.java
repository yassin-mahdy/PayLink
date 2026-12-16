import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Mock ElectroCo. The contract is provisional until checked against the project brief. */
public class MockElectroCo {

    // MODE: success | fail | delay
    static final String MODE = System.getenv().getOrDefault("MODE", "success");
    static final Map<String, String> PAYMENTS = new ConcurrentHashMap<>();
    static final Pattern REFERENCE = Pattern.compile("\"reference\"\\s*:\\s*\"([A-Za-z0-9-]+)\"");

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "9001"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/v1/bills/", MockElectroCo::bill);
        server.createContext("/api/v1/payments", MockElectroCo::payments);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Mock ElectroCo on port " + port + ", mode=" + MODE);
    }

    static void bill(HttpExchange exchange) throws IOException {
        String meter = lastSegment(exchange);
        reply(exchange, 200, "{\"meterNumber\":\"" + meter.replaceAll("[^0-9]", "")
                + "\",\"amount\":\"350.00\"}");
    }

    static void payments(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("GET")) {
            String reference = lastSegment(exchange);
            String status = PAYMENTS.get(reference);
            reply(exchange, status == null ? 404 : 200,
                    result(status == null ? "UNKNOWN" : status));
            return;
        }
        if (!exchange.getRequestMethod().equals("POST")) {
            reply(exchange, 405, result("FAILED"));
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        var matcher = REFERENCE.matcher(body);
        if (!matcher.find()) {
            reply(exchange, 400, result("FAILED"));
            return;
        }
        // The same reference is never processed twice.
        String status = PAYMENTS.computeIfAbsent(matcher.group(1),
                key -> MODE.equals("fail") ? "FAILED" : "SUCCESS");
        if (MODE.equals("delay")) {
            sleep(12_000);
        }
        reply(exchange, 200, result(status));
    }

    static String result(String status) {
        return "{\"status\":\"" + status + "\"}";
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
