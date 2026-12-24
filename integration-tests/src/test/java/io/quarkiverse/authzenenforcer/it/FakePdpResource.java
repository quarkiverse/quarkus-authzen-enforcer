package io.quarkiverse.authzenenforcer.it;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * A PDP that publishes no metadata and permits every request except for the resource id {@code denied}, which it
 * denies, and {@code unavailable}, for which it answers {@code 503}. It permits the action {@code cancel} only on the
 * resource type {@code order}.
 */
public class FakePdpResource implements QuarkusTestResourceLifecycleManager {

    private HttpServer server;

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (!exchange.getRequestURI().getPath().equals("/access/v1/evaluation")) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            if (body.contains("\"id\":\"unavailable\"")) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            // Plain text matching: this class runs outside the application's class loader, where Vert.x JSON fails
            // (ServiceConfigurationError: QuarkusJacksonFactory not a subtype of io.vertx.core.spi.JsonFactory)
            // The action cancel is permitted only with the explicit resource type of the policy authzen:cancel
            boolean permitted = !body.contains("\"id\":\"denied\"")
                    && (!body.contains("\"name\":\"cancel\"") || body.contains("\"type\":\"order\""));
            byte[] out = ("{\"decision\":" + permitted + "}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        return Map.of("quarkus.authzen-enforcer.pdp.url", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Override
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }
}
