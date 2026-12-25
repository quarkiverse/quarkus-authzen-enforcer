package io.quarkiverse.authzenenforcer.runtime.dev;

import java.net.URI;
import java.util.Optional;

import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.client.ClientStatus;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.RoutePreview;
import io.github.authzenenforcer.core.event.MetadataRefresh;
import io.github.authzenenforcer.core.model.PdpMetadata;
import io.github.authzenenforcer.core.model.Resource;
import io.quarkiverse.authzenenforcer.runtime.AuthZenEnforcerConfig;
import io.quarkiverse.authzenenforcer.runtime.ProtectedRoutes;
import io.smallrye.mutiny.Multi;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * The data of the Dev UI pages of the extension, over JSON-RPC. Only in dev mode.
 * <p>
 * None of its methods contacts the PDP: the routes are previewed with the configuration, the state of the client is
 * the one it keeps, and the decisions are the ones already made.
 */
@Singleton
public class AuthZenEnforcerJsonRpcService {

    private final Enforcer enforcer;
    private final AuthZenClient client;
    private final AuthZenEnforcerConfig config;
    private final RecentDecisions decisions;

    AuthZenEnforcerJsonRpcService(Enforcer enforcer, AuthZenClient client, AuthZenEnforcerConfig config,
            RecentDecisions decisions) {
        this.enforcer = enforcer;
        this.client = client;
        this.config = config;
        this.decisions = decisions;
    }

    /**
     * Returns the routes bound to the policies and what their requests are inferred to, with the path variables as
     * placeholders, and the bound methods whose route only a request shows.
     *
     * @return {@code routes} and {@code unchecked}
     */
    public JsonObject getRoutes() {
        ProtectedRoutes protectedRoutes = ProtectedRoutes.of(enforcer, config);
        JsonArray routes = new JsonArray();
        for (ProtectedRoutes.Route route : protectedRoutes.getRoutes()) {
            RoutePreview preview = route.getPreview();
            JsonObject entry = new JsonObject()
                    .put("endpoint", route.getEndpoint())
                    .put("declaredMethod", route.getDeclaredMethod())
                    .put("method", route.getMethod())
                    .put("template", route.getTemplate())
                    .put("policy", route.getPolicy())
                    .put("kind", preview.getKind().name())
                    .put("collection", preview.isCollection());
            preview.getAction().ifPresent(action -> entry.put("action", action));
            preview.getResourceType().ifPresent(type -> entry.put("resourceType", type));
            preview.getResourceId().ifPresent(id -> entry.put("resourceId", id));
            preview.getReason().ifPresent(reason -> entry.put("reason", reason));
            JsonArray ancestors = new JsonArray();
            for (Resource ancestor : preview.getAncestors()) {
                ancestors.add(new JsonObject().put("type", ancestor.getType()).put("id", ancestor.getId()));
            }
            entry.put("ancestors", ancestors);
            routes.add(entry);
        }
        JsonArray unchecked = new JsonArray();
        for (ProtectedRoutes.UncheckedMethod method : protectedRoutes.getUnchecked()) {
            unchecked.add(new JsonObject().put("endpoint", method.getEndpoint()).put("policy", method.getPolicy()));
        }
        return new JsonObject().put("routes", routes).put("unchecked", unchecked);
    }

    /**
     * Returns the PDP that the extension is configured with and the state that the client keeps: its circuit
     * breakers and its last metadata refresh, with the endpoints it found. No credential is part of it.
     *
     * @return {@code url}, {@code discovery} and, if the client keeps a state, {@code status}
     */
    public JsonObject getPdp() {
        JsonObject pdp = new JsonObject()
                .put("url", config.pdp().url())
                .put("discovery", config.pdp().discovery());
        Optional<ClientStatus> status = client.status();
        status.ifPresent(state -> pdp.put("status", status(state)));
        return pdp;
    }

    /**
     * Returns the last requests that the enforcer handled.
     *
     * @return the requests, the newest first
     */
    public JsonArray getDecisions() {
        return decisions.get();
    }

    /**
     * Forgets the last requests that the enforcer handled.
     *
     * @return the requests that are left: none
     */
    public JsonArray clearDecisions() {
        decisions.clear();
        return decisions.get();
    }

    /**
     * Streams each request that the enforcer handles from now on.
     *
     * @return the requests, as they are handled
     */
    public Multi<JsonObject> streamDecisions() {
        return decisions.stream();
    }

    private static JsonObject status(ClientStatus state) {
        JsonObject status = new JsonObject().put("authorizationApiBreaker", state.getAuthorizationApiBreaker().name());
        state.getMetadataDiscoveryBreaker().ifPresent(breaker -> status.put("metadataDiscoveryBreaker", breaker.name()));
        state.getLastMetadataRefresh().ifPresent(refresh -> status.put("lastMetadataRefresh", refresh(refresh)));
        return status;
    }

    private static JsonObject refresh(MetadataRefresh refresh) {
        JsonObject entry = new JsonObject()
                .put("result", refresh.getResult().name())
                .put("time", refresh.getTime().toString())
                .put("location", refresh.getLocation().toString());
        refresh.getMetadata().ifPresent(metadata -> entry.put("metadata", metadata(metadata)));
        refresh.getFailure().ifPresent(failure -> entry.put("failure", failure.getMessage()));
        return entry;
    }

    private static JsonObject metadata(PdpMetadata metadata) {
        JsonObject entry = new JsonObject()
                .put("policyDecisionPoint", metadata.getPolicyDecisionPoint())
                .put("accessEvaluationEndpoint", metadata.getAccessEvaluationEndpoint().toString());
        metadata.getAccessEvaluationsEndpoint().map(URI::toString)
                .ifPresent(uri -> entry.put("accessEvaluationsEndpoint", uri));
        metadata.getSearchSubjectEndpoint().map(URI::toString).ifPresent(uri -> entry.put("searchSubjectEndpoint", uri));
        metadata.getSearchResourceEndpoint().map(URI::toString)
                .ifPresent(uri -> entry.put("searchResourceEndpoint", uri));
        metadata.getSearchActionEndpoint().map(URI::toString).ifPresent(uri -> entry.put("searchActionEndpoint", uri));
        entry.put("capabilities", new JsonArray(metadata.getCapabilities()));
        return entry;
    }
}
