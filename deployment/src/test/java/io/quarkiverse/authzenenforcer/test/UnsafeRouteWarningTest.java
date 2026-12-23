package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.logging.Level;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * At startup, each route bound to the policy whose requests will be denied without asking the PDP gets one warning:
 * bound by its method or by its class. A safe bound route, an unbound route, and a method of a bound class with a
 * security annotation of its own get none. The requests are still denied.
 */
class UnsafeRouteWarningTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(TenantReports.class, Papers.class, Drafts.class, FakePdp.class,
                    TestApp.class)))
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> {
                List<String> messages = records.stream().map(record -> record.getMessage()).sorted().toList();
                assertEquals(3, messages.size(), "startup warnings: " + messages);
                assertWarning(messages.get(0), Drafts.class, "raw", "GET /drafts/{id}/{revision}/raw");
                assertWarning(messages.get(1), Papers.class, "version", "GET /papers/{id}/{version}");
                assertWarning(messages.get(2), TenantReports.class, "list", "GET /{tenant}/reports");
            });

    @Test
    void stillDeniesTheRequestsOfAnUnsafeRoute() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/papers/42/2").then().statusCode(403);
        given().header("Authorization", TestApp.ALICE).get("/papers/42").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
    }

    private static void assertWarning(String message, Class<?> resource, String method, String route) {
        String prefix = "Requests to " + resource.getName() + "#" + method + " (" + route + ") will be denied without"
                + " asking the PDP: ";
        assertTrue(message.startsWith(prefix), message);
        assertTrue(message.length() > prefix.length(), "no reason in " + message);
    }

    @Path("/{tenant}/reports")
    @AuthorizationPolicy(name = "authzen")
    public static class TenantReports {

        @GET
        public String list() {
            return "reports";
        }
    }

    @Path("/papers")
    public static class Papers {

        @GET
        @Path("/{id}")
        @AuthorizationPolicy(name = "authzen")
        public String read() {
            return "paper";
        }

        @GET
        @Path("/{id}/{version}")
        @AuthorizationPolicy(name = "authzen")
        public String version() {
            return "version";
        }

        // Not bound: no warning, although its route could not be inferred
        @GET
        @Path("/{id}/{version}/{page}")
        public String page() {
            return "page";
        }
    }

    @Path("/drafts")
    @AuthorizationPolicy(name = "authzen")
    public static class Drafts {

        // Bound by the class
        @GET
        @Path("/{id}/{revision}/raw")
        public String raw() {
            return "raw";
        }

        // A security annotation of its own: not bound to the policy
        @GET
        @Path("/{id}/{revision}")
        @RolesAllowed("admin")
        public String revision() {
            return "revision";
        }
    }
}
