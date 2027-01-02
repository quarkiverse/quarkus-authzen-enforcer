package io.quarkiverse.authzenenforcer.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.vertx.core.json.JsonObject;

/**
 * A PDP that publishes no metadata, records the evaluation requests, and denies the resource id {@code denied}
 * and the action {@code forbidden}. It answers Access Evaluations requests too, with the defaults of the request and
 * {@code deny_on_first_deny} when the request asks for it. For the resource id {@code unavailable} it answers {@code 503}, as
 * an unavailable
 * PDP, for {@code rejected} {@code 401}, as a PDP that rejects the PEP's credential, and for {@code slow} it answers
 * after {@link #SLOW}. For {@code nonce} it requires {@link #NONCE} in the DPoP proof. It also records the path of every
 * request, the metadata request included, and issues tokens
 * at {@link #TOKEN_PATH}.
 *
 * <p>
 * The test class is loaded twice, by JUnit and by the Quarkus application class loader. One server serves both:
 * its URL and its record are kept in the system properties, as JDK types that both loaders share.
 */
final class FakePdp {

    /** One recorded evaluation request. */
    record Request(String body, String authorization, String traceparent, String dpop) {
    }

    private static final String URL_KEY = FakePdp.class.getName() + ".url";
    private static final String RECORD_KEY = FakePdp.class.getName() + ".record";
    private static final String PATHS_KEY = FakePdp.class.getName() + ".paths";
    private static final String TOKENS_KEY = FakePdp.class.getName() + ".tokens";

    /** Path of the token endpoint, which issues the bearer tokens {@code oidc-token-1}, {@code oidc-token-2}, ... */
    static final String TOKEN_PATH = "/token";

    /** How long the PDP takes to answer for the resource id {@code slow}. */
    static final Duration SLOW = Duration.ofSeconds(2);

    /** The DPoP nonce that the PDP requires for the resource id {@code nonce}. */
    static final String NONCE = "pdp-nonce-1";

    private FakePdp() {
    }

    static synchronized String url() {
        String url = System.getProperty(URL_KEY);
        if (url == null) {
            url = "http://127.0.0.1:" + start().getAddress().getPort();
            System.setProperty(URL_KEY, url);
        }
        return url;
    }

    static List<Request> requests() {
        return record().stream().map(r -> new Request(r[0], r[1], r[2], r[3])).toList();
    }

    static List<String> bodies() {
        return record().stream().map(r -> r[0]).toList();
    }

    /** Returns the body of the only evaluation request, parsed; fails if there was not exactly one. */
    static JsonObject onlyRequest() {
        List<String> bodies = bodies();
        if (bodies.size() != 1) {
            throw new AssertionError("expected one PDP request, got " + bodies);
        }
        return new JsonObject(bodies.get(0));
    }

    /** Returns the paths of all requests since the last {@link #clear()}, in their order. */
    static List<String> paths() {
        return List.copyOf(pathRecord());
    }

    static void clear() {
        record().clear();
        pathRecord().clear();
    }

    @SuppressWarnings("unchecked")
    private static List<String> pathRecord() {
        return (List<String>) System.getProperties().computeIfAbsent(PATHS_KEY, k -> new CopyOnWriteArrayList<String>());
    }

    @SuppressWarnings("unchecked")
    private static List<String[]> record() {
        return (List<String[]>) System.getProperties().computeIfAbsent(RECORD_KEY, k -> new CopyOnWriteArrayList<String[]>());
    }

    private static void record(String body, Headers headers) {
        record().add(new String[] { body, headers.getFirst("Authorization"), headers.getFirst("traceparent"),
                headers.getFirst("DPoP") });
    }

    // The nonce claim of a proof, or null; the tests verify the proof itself
    private static String nonce(String proof) {
        if (proof == null) {
            return null;
        }
        byte[] claims = Base64.getUrlDecoder().decode(proof.split("\\.")[1]);
        return new JsonObject(new String(claims, StandardCharsets.UTF_8)).getString("nonce");
    }

    private static HttpServer start() {
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            pathRecord().add(exchange.getRequestURI().getPath());
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (exchange.getRequestURI().getPath().equals(TOKEN_PATH)) {
                issueToken(exchange);
                return;
            }
            if (exchange.getRequestURI().getPath().equals("/access/v1/evaluations")) {
                record(body, exchange.getRequestHeaders());
                evaluations(exchange, new JsonObject(body));
                return;
            }
            if (!exchange.getRequestURI().getPath().equals("/access/v1/evaluation")) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            record(body, exchange.getRequestHeaders());
            JsonObject request = new JsonObject(body);
            String resourceId = request.getJsonObject("resource").getString("id");
            if ("slow".equals(resourceId)) {
                pause();
            }
            if ("unavailable".equals(resourceId) || "rejected".equals(resourceId)) {
                exchange.sendResponseHeaders("unavailable".equals(resourceId) ? 503 : 401, -1);
                exchange.close();
                return;
            }
            if ("nonce".equals(resourceId) && !NONCE.equals(nonce(exchange.getRequestHeaders().getFirst("DPoP")))) {
                exchange.getResponseHeaders().add("WWW-Authenticate", "DPoP error=\"use_dpop_nonce\"");
                exchange.getResponseHeaders().add("DPoP-Nonce", NONCE);
                exchange.sendResponseHeaders(401, -1);
                exchange.close();
                return;
            }
            boolean deny = "denied".equals(resourceId)
                    || "forbidden".equals(request.getJsonObject("action").getString("name"));
            byte[] out = ("{\"decision\":" + !deny + "}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        // A slow answer must not hold up the requests of other tests
        server.setExecutor(Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task, "fake-pdp");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        return server;
    }

    private static void evaluations(HttpExchange exchange, JsonObject request) throws IOException {
        JsonObject options = request.getJsonObject("options");
        boolean stopAtDeny = options != null && "deny_on_first_deny".equals(options.getString("evaluations_semantic"));
        StringBuilder out = new StringBuilder("{\"evaluations\":[");
        int answered = 0;
        for (Object item : request.getJsonArray("evaluations")) {
            JsonObject evaluation = (JsonObject) item;
            JsonObject resource = evaluation.containsKey("resource") ? evaluation.getJsonObject("resource")
                    : request.getJsonObject("resource");
            JsonObject action = evaluation.containsKey("action") ? evaluation.getJsonObject("action")
                    : request.getJsonObject("action");
            if ("unavailable".equals(resource.getString("id"))) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            boolean deny = "denied".equals(resource.getString("id")) || "forbidden".equals(action.getString("name"));
            out.append(answered++ == 0 ? "" : ",").append("{\"decision\":").append(!deny).append('}');
            if (deny && stopAtDeny) {
                break;
            }
        }
        byte[] bytes = out.append("]}").toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    // Client credentials grant; the tokens are numbered, so that the tests see which one the PEP sent
    private static void issueToken(HttpExchange exchange) throws IOException {
        int number = tokenCounter().incrementAndGet();
        byte[] out = ("{\"access_token\":\"oidc-token-" + number
                + "\",\"token_type\":\"Bearer\",\"expires_in\":300}").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, out.length);
        exchange.getResponseBody().write(out);
        exchange.close();
    }

    private static AtomicInteger tokenCounter() {
        return (AtomicInteger) System.getProperties().computeIfAbsent(TOKENS_KEY, k -> new AtomicInteger());
    }

    private static void pause() {
        try {
            Thread.sleep(SLOW);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
