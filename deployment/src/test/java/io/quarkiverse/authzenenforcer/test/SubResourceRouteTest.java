package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.logging.Level;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * The method of a sub-resource has a route only a request shows, through the locators that lead to it: the startup
 * check leaves it out, without a warning, and says so at debug level. Its requests are still enforced.
 */
class SubResourceRouteTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Folders.class, Folder.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.log.category.\"io.quarkiverse.authzenenforcer.runtime\".level", "DEBUG")
            .overrideConfigKey("quarkus.log.category.\"io.quarkiverse.authzenenforcer.runtime\".min-level", "DEBUG")
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.FINE.intValue())
            .assertLogRecords(records -> {
                List<String> messages = records.stream().map(record -> record.getMessage()).toList();
                records.forEach(record -> assertTrue(record.getLevel().intValue() < Level.WARNING.intValue(),
                        record.getMessage()));
                assertTrue(messages.contains(Folder.class.getName() + "#read is bound to the authzen policy, but its"
                        + " route is only known at request time; it is not checked at startup"), messages.toString());
            });

    @Test
    void stillEnforcesTheRequestsOfTheSubResource() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/folders/7/files/3").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
        String body = FakePdp.requests().get(0).body();
        // The resource of the route that the policy sees, the locator's variable as its parent
        assertTrue(body.contains("\"resource\":{\"type\":\"files\",\"id\":\"3\""), body);
        String parent = body.substring(body.indexOf("\"parent\":"), body.indexOf("\"ancestors\""));
        assertTrue(parent.contains("\"type\":\"folders\"") && parent.contains("\"id\":\"7\""), body);
    }

    @Path("/folders")
    public static class Folders {

        @Path("/{folder}")
        public Folder folder() {
            return new Folder();
        }
    }

    @AuthorizationPolicy(name = "authzen")
    public static class Folder {

        @GET
        @Path("/files/{id}")
        public String read() {
            return "file";
        }
    }
}
