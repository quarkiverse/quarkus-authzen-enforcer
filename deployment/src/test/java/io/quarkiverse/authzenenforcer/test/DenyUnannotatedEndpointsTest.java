package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.security.PermissionsAllowed;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * With {@code quarkus.security.jaxrs.deny-unannotated-endpoints}, as an application that leaves deny-by-default
 * enforcement sets it: an endpoint without a security annotation is denied without asking the PDP, while the methods
 * of a class bound to the policy, those without an annotation of their own among them, and a permission check still ask
 * it.
 */
class DenyUnannotatedEndpointsTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Unannotated.class, Bound.class, Permissions.class,
                    FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.security.jaxrs.deny-unannotated-endpoints", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.resource-type", "document");

    @Test
    void deniesAnEndpointWithoutAnnotationWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/unannotated").then().statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }

    @Test
    void asksThePdpForTheMethodsOfABoundClass() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/bound/7").then().statusCode(200);

        assertEquals("read", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Test
    void asksThePdpForAPermission() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/handbook").then().statusCode(200);

        assertEquals("handbook", FakePdp.onlyRequest().getJsonObject("resource").getString("id"));
    }

    @Path("/unannotated")
    public static class Unannotated {

        @GET
        public String get() {
            return "open";
        }
    }

    @Path("/bound")
    @AuthorizationPolicy(name = "authzen")
    public static class Bound {

        @GET
        @Path("/{id}")
        public String read() {
            return "bound";
        }
    }

    @Path("/permissions")
    public static class Permissions {

        @GET
        @Path("/handbook")
        @PermissionsAllowed("handbook:read")
        public String handbook() {
            return "handbook";
        }
    }
}
