package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;
import io.vertx.core.json.JsonObject;

/**
 * The values of the application's {@link RouteOverrides} bean win over the inference and lose to those of a policy
 * {@code authzen:<name>}, value by value. The startup check previews the routes with them: here, it has no warning,
 * although {@code POST /reports/{id}/publish} cannot be inferred and the action mapper exempts {@code DELETE}.
 */
class RouteOverridesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(Reports.class, Invoices.class, Beans.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.archive.action", "archive")
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(0, records.size(), "startup warnings: " + records));

    @BeforeEach
    void clear() {
        FakePdp.clear();
    }

    @Test
    void asksWithTheValuesOfTheRouteAndTheMethod() {
        given().header("Authorization", TestApp.ALICE).post("/reports/7/publish").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("publish", request.getJsonObject("action").getString("name"));
        assertEquals(new JsonObject().put("type", "reports").put("id", "7"), request.getJsonObject("resource"));
        assertEquals(new JsonObject().put("channel", "web"), request.getJsonObject("context"));
    }

    @Test
    void combinesTheValuesOfAMethodWithThoseOfEveryMethod() {
        given().header("Authorization", TestApp.ALICE).get("/reports/7").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("view", request.getJsonObject("action").getString("name"));
        assertEquals("report", request.getJsonObject("resource").getString("type"));
    }

    @Test
    void asksAboutHeadWithTheValuesOfGet() {
        given().header("Authorization", TestApp.ALICE).head("/reports/7").then().statusCode(200);

        assertEquals("view", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Test
    void anActionEnforcesAMethodThatTheActionMapperExempts() {
        given().header("Authorization", TestApp.ALICE).delete("/reports/7").then().statusCode(200);

        assertEquals("remove", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Test
    void theValuesOfANamedPolicyWinValueByValue() {
        given().header("Authorization", TestApp.ALICE).post("/reports/7/archive").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("archive", request.getJsonObject("action").getString("name"));
        assertEquals("report", request.getJsonObject("resource").getString("type"));
    }

    @Test
    void asksWithThePathParametersThatAnEntryNames() {
        given().header("Authorization", TestApp.ALICE).get("/acme/invoices/7").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "invoice").put("id", "7")
                .put("properties", new JsonObject().put("tenant", "acme")), FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Test
    void deniesAnInvalidPathParameterOfSuchARouteWithoutAskingThePdp() {
        given().header("Authorization", TestApp.ALICE).get("/" + "x".repeat(1025) + "/invoices/7").then().statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }

    @Path("/{tenant}/invoices")
    @AuthorizationPolicy(name = "authzen")
    public static class Invoices {

        @GET
        @Path("/{id}")
        public String read() {
            return "invoice";
        }
    }

    @Path("/reports")
    @AuthorizationPolicy(name = "authzen")
    public static class Reports {

        @GET
        @Path("/{id}")
        public String read() {
            return "report";
        }

        @DELETE
        @Path("/{id}")
        public String delete() {
            return "deleted";
        }

        @POST
        @Path("/{id}/publish")
        public String publish() {
            return "published";
        }

        @POST
        @Path("/{id}/archive")
        @AuthorizationPolicy(name = "authzen:archive")
        public String archive() {
            return "archived";
        }
    }

    public static class Beans {

        @Produces
        @Singleton
        RouteOverrides routeOverrides() {
            return RouteOverrides.builder()
                    .route("/reports/{id}", PermissionSpec.builder().resourceType("report").build())
                    .route("GET", "/reports/{id}", PermissionSpec.builder().action("view").build())
                    .route("DELETE", "/reports/{id}", PermissionSpec.builder().action("remove").build())
                    .route("POST", "/reports/{id}/publish",
                            PermissionSpec.builder().action("publish").context("channel", "web").build())
                    .route("/{tenant}/invoices/{id}", PermissionSpec.builder().resourceType("invoice")
                            .resourceId("{id}").resourceProperty("tenant", "{tenant}").build())
                    .route("/reports/{id}/archive",
                            PermissionSpec.builder().action("overridden").resourceType("report").build())
                    .build();
        }

        @Produces
        @Singleton
        ActionMapper actionMapper() {
            return ActionMapper.builder().notEnforced("DELETE").build();
        }
    }
}
