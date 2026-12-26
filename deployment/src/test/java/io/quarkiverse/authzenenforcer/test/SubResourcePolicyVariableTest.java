package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;
import io.vertx.core.json.JsonObject;

/**
 * A sub-resource whose policy uses a path parameter of its locator: the startup check does not see its routes, so a
 * request through a locator without that parameter is denied when it arrives, without asking the PDP.
 */
class SubResourcePolicyVariableTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Shelves.class, Shelf.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.shelf.action", "read")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.shelf.resource-type", "shelf")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.shelf.resource-id", "{shelf}")
            .setLogRecordPredicate(record -> record.getLoggerName().startsWith("io.quarkiverse.authzenenforcer")
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(
                    List.of("The authzen:shelf policy cannot be applied to /shelves/shared/books/{book}: the policy"
                            + " authzen:shelf uses the path parameter shelf, which the route does not have. Denied"),
                    records.stream().map(record -> record.getMessage()).toList()));

    @Test
    void asksAboutThePathParameterOfTheLocator() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/shelves/7/books/3").then().statusCode(200);

        JsonObject resource = FakePdp.onlyRequest().getJsonObject("resource");
        assertEquals("shelf", resource.getString("type"));
        assertEquals("7", resource.getString("id"));
    }

    @Test
    void deniesARouteWithoutThePathParameter() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/shelves/shared/books/3").then().statusCode(403);

        assertEquals(List.of(), FakePdp.paths());
    }

    @Path("/shelves")
    public static class Shelves {

        @Path("/{shelf}")
        public Shelf shelf() {
            return new Shelf();
        }

        @Path("/shared")
        public Shelf shared() {
            return new Shelf();
        }
    }

    @AuthorizationPolicy(name = "authzen:shelf")
    public static class Shelf {

        @GET
        @Path("/books/{book}")
        public String read() {
            return "book";
        }
    }
}
