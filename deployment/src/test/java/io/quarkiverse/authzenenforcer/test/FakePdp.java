package io.quarkiverse.authzenenforcer.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;

import io.vertx.core.json.JsonObject;

/**
 * A PDP that publishes no metadata, records the evaluation requests, and denies the resource id {@code denied}
 * and the action {@code forbidden}. For the resource id {@code unavailable} it answers {@code 503}, as an unavailable
 * PDP, for {@code rejected} {@code 401}, as a PDP that rejects the PEP's credential, and for {@code slow} it answers
 * after {@link #SLOW}. It also records the path of every request, the metadata request included.
 *
 * <p>
 * The test class is loaded twice, by JUnit and by the Quarkus application class loader. One server serves both:
 * its URL and its record are kept in the system properties, as JDK types that both loaders share.
 */
final class FakePdp {

    /** One recorded evaluation request. */
    record Request(String body, String authorization) {
    }

    private static final String URL_KEY = FakePdp.class.getName() + ".url";
    private static final String RECORD_KEY = FakePdp.class.getName() + ".record";
    private static final String PATHS_KEY = FakePdp.class.getName() + ".paths";

    /** How long the PDP takes to answer for the resource id {@code slow}. */
    static final Duration SLOW = Duration.ofSeconds(2);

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
        return record().stream().map(r -> new Request(r[0], r[1])).toList();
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
            if (!exchange.getRequestURI().getPath().equals("/access/v1/evaluation")) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            record().add(new String[] { body, exchange.getRequestHeaders().getFirst("Authorization") });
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

    private static void pause() {
        try {
            Thread.sleep(SLOW);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
