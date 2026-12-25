package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.devui.tests.DevUIJsonRPCTest;
import io.quarkus.test.QuarkusDevModeTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;
import tools.jackson.databind.JsonNode;

/**
 * In dev mode, the Dev UI services report the protected routes with what their requests are inferred to, the PDP with
 * the state of the client, and the last decisions without the values of the requests.
 */
class DevUiTest extends DevUIJsonRPCTest {

    @RegisterExtension
    static final QuarkusDevModeTest app = new QuarkusDevModeTest()
            .withApplicationRoot(jar -> jar.addClasses(Papers.class, FakePdp.class, TestApp.class)
                    .addAsResource(new StringAsset(String.join("\n",
                            "quarkus.authzen-enforcer.pdp.url=" + FakePdp.url(),
                            "quarkus.keycloak.devservices.enabled=false",
                            "quarkus.http.auth.basic=true",
                            "quarkus.security.users.embedded.enabled=true",
                            "quarkus.security.users.embedded.plain-text=true",
                            "quarkus.security.users.embedded.users.alice=alice",
                            "quarkus.otel.sdk.disabled=true",
                            // Dev mode listens on 8080 by default, which may be taken where the tests run
                            "quarkus.http.port=0")), "application.properties"));

    DevUiTest() {
        super("quarkus-authzen-enforcer");
    }

    @Test
    void reportsTheRoutesWithTheirRequests() throws Exception {
        JsonNode result = executeJsonRPCMethod("getRoutes");
        List<String> routes = new ArrayList<>();
        result.get("routes").forEach(route -> routes.add(route.get("method").asString() + " "
                + route.get("template").asString() + " " + route.get("kind").asString()));
        assertEquals(List.of("GET /papers/{id} EVALUATE", "HEAD /papers/{id} EVALUATE",
                "POST /papers/{id}/archive REFUSED"), routes);

        JsonNode read = result.get("routes").get(0);
        assertEquals(Papers.class.getName() + "#read", read.get("endpoint").asString());
        assertEquals("authzen", read.get("policy").asString());
        assertEquals("read", read.get("action").asString());
        assertEquals("papers", read.get("resourceType").asString());
        assertEquals("{id}", read.get("resourceId").asString());
        assertFalse(read.get("collection").asBoolean());

        JsonNode head = result.get("routes").get(1);
        assertEquals("GET", head.get("declaredMethod").asString());
        assertEquals("read", head.get("action").asString());

        JsonNode archive = result.get("routes").get(2);
        assertFalse(archive.has("action"));
        assertFalse(archive.get("reason").asString().isEmpty());
        assertEquals(0, result.get("unchecked").size());
    }

    @Test
    void reportsThePdpWithoutContactingIt() throws Exception {
        FakePdp.clear();

        JsonNode pdp = executeJsonRPCMethod("getPdp");

        assertEquals(FakePdp.url(), pdp.get("url").asString());
        assertTrue(pdp.get("discovery").asBoolean());
        assertEquals("CLOSED", pdp.get("status").get("authorizationApiBreaker").asString());
        assertEquals(List.of(), FakePdp.paths());
    }

    @Test
    void reportsTheLastDecisionsWithoutTheValuesOfTheRequests() throws Exception {
        executeJsonRPCMethod("clearDecisions");

        given().header("Authorization", TestApp.ALICE).get("/papers/first-draft").then().statusCode(200);
        given().header("Authorization", TestApp.ALICE).get("/papers/denied").then().statusCode(403);
        given().header("Authorization", TestApp.ALICE).post("/papers/first-draft/archive").then().statusCode(403);

        JsonNode decisions = awaitDecisions(3);
        assertEquals("REFUSED", decisions.get(0).get("outcome").asString());
        assertEquals("POST", decisions.get(0).get("method").asString());
        assertEquals("/papers/{id}/archive", decisions.get(0).get("route").asString());
        assertFalse(decisions.get(0).get("reason").asString().isEmpty());
        assertEquals("DENIED", decisions.get(1).get("outcome").asString());
        assertEquals("PERMITTED", decisions.get(2).get("outcome").asString());
        assertEquals("ROUTE", decisions.get(2).get("kind").asString());
        assertEquals("GET /papers/{id}", decisions.get(2).get("method").asString() + " "
                + decisions.get(2).get("route").asString());
        // The route pattern, not the path: no resource id, and no subject
        String all = decisions.toString();
        assertFalse(all.contains("denied") || all.contains("first-draft") || all.contains("alice"), all);

        assertEquals(0, executeJsonRPCMethod("clearDecisions").size());
    }

    // The enforcer hands its events to the listeners on a thread of its own
    private JsonNode awaitDecisions(int count) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        JsonNode decisions = executeJsonRPCMethod("getDecisions");
        while (decisions.size() < count && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
            decisions = executeJsonRPCMethod("getDecisions");
        }
        assertEquals(count, decisions.size(), decisions.toString());
        return decisions;
    }

    @Path("/papers")
    @AuthorizationPolicy(name = "authzen")
    public static class Papers {

        @GET
        @Path("/{id}")
        public String read() {
            return "paper";
        }

        @POST
        @Path("/{id}/archive")
        public String archive() {
            return "archived";
        }
    }
}
