package io.quarkiverse.authzenenforcer.runtime.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.authzenenforcer.core.PdpCommunicationException;
import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.client.ClientStatus;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.event.BreakerTransition;
import io.github.authzenenforcer.core.event.MetadataRefresh;
import io.github.authzenenforcer.core.model.PdpMetadata;
import io.quarkiverse.authzenenforcer.runtime.AuthZenEnforcerConfig;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

class AuthZenEnforcerJsonRpcServiceTest {

    private static final String PDP = "https://pdp.example.com";
    private static final URI LOCATION = URI.create(PDP + "/.well-known/authzen-configuration");
    private static final Instant TIME = Instant.parse("2026-12-26T10:00:00Z");

    @Test
    void reportsTheEndpointsOfTheLastMetadataRefresh() {
        PdpMetadata metadata = PdpMetadata.builder()
                .policyDecisionPoint(PDP)
                .accessEvaluationEndpoint(URI.create(PDP + "/evaluation"))
                .accessEvaluationsEndpoint(URI.create(PDP + "/evaluations"))
                .searchSubjectEndpoint(URI.create(PDP + "/search/subject"))
                .searchResourceEndpoint(URI.create(PDP + "/search/resource"))
                .searchActionEndpoint(URI.create(PDP + "/search/action"))
                .capability("urn:example:capability")
                .build();

        JsonObject refresh = lastRefresh(MetadataRefresh.builder()
                .result(MetadataRefresh.Result.FRESH).location(LOCATION).time(TIME).metadata(metadata).build());

        assertEquals(new JsonObject()
                .put("result", "FRESH")
                .put("time", TIME.toString())
                .put("location", LOCATION.toString())
                .put("metadata", new JsonObject()
                        .put("policyDecisionPoint", PDP)
                        .put("accessEvaluationEndpoint", PDP + "/evaluation")
                        .put("accessEvaluationsEndpoint", PDP + "/evaluations")
                        .put("searchSubjectEndpoint", PDP + "/search/subject")
                        .put("searchResourceEndpoint", PDP + "/search/resource")
                        .put("searchActionEndpoint", PDP + "/search/action")
                        .put("capabilities", new JsonArray().add("urn:example:capability"))),
                refresh);
    }

    @Test
    void reportsAFailedMetadataRefreshByItsMessage() {
        JsonObject refresh = lastRefresh(MetadataRefresh.builder()
                .result(MetadataRefresh.Result.FAILED).location(LOCATION).time(TIME)
                .failure(new PdpCommunicationException("PDP request failed", new IllegalStateException("cause")))
                .build());

        assertEquals(new JsonObject()
                .put("result", "FAILED")
                .put("time", TIME.toString())
                .put("location", LOCATION.toString())
                .put("failure", "PDP request failed"), refresh);
    }

    private static JsonObject lastRefresh(MetadataRefresh refresh) {
        ClientStatus status = ClientStatus.builder()
                .authorizationApiBreaker(BreakerTransition.State.CLOSED)
                .metadataDiscoveryBreaker(BreakerTransition.State.CLOSED)
                .lastMetadataRefresh(refresh)
                .build();
        AuthZenClient client = stub(AuthZenClient.class, Map.of("status", Optional.of(status)));
        AuthZenEnforcerConfig.PdpConfig pdp = stub(AuthZenEnforcerConfig.PdpConfig.class,
                Map.of("url", PDP, "discovery", true));
        AuthZenEnforcerConfig config = stub(AuthZenEnforcerConfig.class, Map.of("pdp", pdp));
        AuthZenEnforcerJsonRpcService service = new AuthZenEnforcerJsonRpcService(Enforcer.builder(client).build(),
                client, config, new RecentDecisions());
        return service.getPdp().getJsonObject("status").getJsonObject("lastMetadataRefresh");
    }

    // Answers the named methods; any other call fails the test
    private static <T> T stub(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, arguments) -> {
                    if (!answers.containsKey(method.getName())) {
                        throw new UnsupportedOperationException(method.toString());
                    }
                    return answers.get(method.getName());
                }));
    }
}
