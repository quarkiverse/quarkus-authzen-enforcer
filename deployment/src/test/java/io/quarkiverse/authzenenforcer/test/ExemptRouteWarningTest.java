package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HEAD;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * At startup, each bound route that an exempt method lets through without asking the PDP gets one warning, including
 * {@code HEAD} for a {@code GET} method that has no {@code HEAD} method of its own. Such requests are let through.
 */
class ExemptRouteWarningTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(Papers.class, Drafts.class, ExemptHead.class, FakePdp.class, TestApp.class)))
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> {
                List<String> messages = records.stream().map(record -> record.getMessage()).sorted().toList();
                assertEquals(List.of(letThrough(Drafts.class, "exists", "HEAD /drafts/{id}"),
                        letThrough(Papers.class, "read", "GET /papers/{id}")), messages);
            });

    @Test
    void letsHeadRequestsThroughWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).head("/papers/42").then().statusCode(200);
        given().header("Authorization", TestApp.ALICE).head("/drafts/42").then().statusCode(204);

        assertEquals(0, FakePdp.requests().size());
    }

    private static String letThrough(Class<?> resource, String method, String route) {
        return "Requests to " + resource.getName() + "#" + method + " (" + route + ") with method HEAD are let through"
                + " without asking the PDP: the action mapper exempts the method. Bind the endpoint to a policy"
                + " authzen:<name> that sets the action to enforce them";
    }

    @Path("/papers")
    @AuthorizationPolicy(name = "authzen")
    public static class Papers {

        @GET
        @Path("/{id}")
        public String read() {
            return "paper";
        }
    }

    // A GET method with a HEAD method of its own: the HEAD method is reported as itself, and the GET method's HEAD
    // is not reported again
    @Path("/drafts")
    @AuthorizationPolicy(name = "authzen")
    public static class Drafts {

        @GET
        @Path("/{id}")
        public String read() {
            return "draft";
        }

        @HEAD
        @Path("/{id}")
        public void exists() {
        }
    }

    public static class ExemptHead {

        @Produces
        @Singleton
        ActionMapper actionMapper() {
            return ActionMapper.builder().notEnforced("HEAD").build();
        }
    }
}
