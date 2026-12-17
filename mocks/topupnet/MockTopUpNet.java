import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mock TopUpNet (mobile top-up). Answers "accepted" first, then calls PayLink's callback URL later.
 * The contract and the callback body are provisional until checked against the brief (AMB-16).
 *
 * MODE: success | fail | duplicate (sends the success callback twice, hard case 6) | delay (never answers in time)
 * CALLBACK_URL: where the callback goes (default http://localhost:8080/api/v1/callbacks/topupnet)
 * CALLBACK_DELAY_SECONDS: wait before the callback (default 5; real TopUpNet takes minutes)
 */
public class MockTopUpNet {

    static final String MODE = System.getenv().getOrDefault("MODE", "success");
    static final String CALLBACK_URL = System.getenv()
            .getOrDefault("CALLBACK_URL", "http://localhost:8080/api/v1/callbacks/topupnet");
    static final long CALLBACK_DELAY = Long.parseLong(System.getenv().getOrDefault("CALLBACK_DELAY_SECONDS", "5"));

    static final Map<String, String> TOPUPS = new ConcurrentHashMap<>();
    static final Pattern REFERENCE = Pattern.compile("\"reference\"\\s*:\\s*\"([A-Za-z0-9-]+)\"");
    static final ScheduledExecutorService SCHEDULER = Executors.newScheduledThreadPool(2);
    static final HttpClient CLIENT = HttpClient.newHttpClient();

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "9003"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/v1/topups", MockTopUpNet::topups);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Mock TopUpNet on port " + port + ", mode=" + MODE + ", callback=" + CALLBACK_URL);
    }

    static void topups(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("GET")) {
            String path = exchange.getRequestURI().getPath();
            String status = TOPUPS.get(path.substring(path.lastIndexOf('/') + 1));
            reply(exchange, status == null ? 404 : 200, json(status == null ? "UNKNOWN" : status));
            return;
        }
        if (!exchange.getRequestMethod().equals("POST")) {
            reply(exchange, 405, json("FAILED"));
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Matcher matcher = REFERENCE.matcher(body);
        if (!matcher.find()) {
            reply(exchange, 400, json("FAILED"));
            return;
        }
        String reference = matcher.group(1);
        // The same reference is accepted once and gets one callback sequence only.
        if (TOPUPS.putIfAbsent(reference, "PENDING") == null) {
            SCHEDULER.schedule(() -> finish(reference), CALLBACK_DELAY, TimeUnit.SECONDS);
        }
        if (MODE.equals("delay")) {
            sleep(12_000);
        }
        reply(exchange, 200, json("ACCEPTED"));
    }

    static void finish(String reference) {
        String finalStatus = MODE.equals("fail") ? "FAILED" : "SUCCESS";
        TOPUPS.put(reference, finalStatus);
        sendCallback(reference, finalStatus);
        if (MODE.equals("duplicate")) {
            sendCallback(reference, finalStatus);
        }
    }

    static void sendCallback(String reference, String status) {
        String body = "{\"reference\":\"" + reference + "\",\"status\":\"" + status + "\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(CALLBACK_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            System.out.println("Callback " + status + " for " + reference + " -> HTTP " + response.statusCode());
        } catch (IOException e) {
            System.out.println("Callback for " + reference + " could not be delivered: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static String json(String status) {
        return "{\"status\":\"" + status + "\"}";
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
