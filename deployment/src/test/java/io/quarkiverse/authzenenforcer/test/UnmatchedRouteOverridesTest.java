package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * At startup, each entry of the {@link RouteOverrides} bean that applies to no bound route gets a warning. The pattern
 * is the template with the HTTP root path; an entry for {@code HEAD} applies to a {@code GET} method.
 */
class UnmatchedRouteOverridesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Papers.class, Beans.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.http.root-path", "/base")
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(List.of(
                    "The RouteOverrides bean has values for /papers/{id}, but no resource method bound to an authzen"
                            + " policy has that route",
                    "The RouteOverrides bean has values for GET /base/papers/open, but no resource method bound to an"
                            + " authzen policy has that route",
                    "The RouteOverrides bean has values for POST /base/papers/{id}, but the resource methods of that"
                            + " route that are bound to an authzen policy serve other methods"),
                    records.stream().map(record -> record.getMessage()).sorted().toList()));

    @Test
    void stillAsksWithTheMatchingEntry() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).head("/papers/7").then().statusCode(200);

        assertEquals("probe", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Path("/papers")
    public static class Papers {

        @GET
        @Path("/{id}")
        @AuthorizationPolicy(name = "authzen")
        public String read() {
            return "paper";
        }

        // Bound to no policy
        @GET
        @Path("/open")
        public String open() {
            return "open";
        }
    }

    public static class Beans {

        @Produces
        @Singleton
        RouteOverrides routeOverrides() {
            PermissionSpec view = PermissionSpec.builder().action("view").build();
            return RouteOverrides.builder()
                    .route("HEAD", "/base/papers/{id}", PermissionSpec.builder().action("probe").build())
                    .route("POST", "/base/papers/{id}", view)
                    .route("/papers/{id}", view)
                    .route("GET", "/base/papers/open", view)
                    .build();
        }
    }
}
