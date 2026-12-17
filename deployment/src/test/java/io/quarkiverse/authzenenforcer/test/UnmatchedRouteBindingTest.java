package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** Bound by path configuration at the Vert.x level, the policy runs before a resource method is matched. */
class UnmatchedRouteBindingTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OpenResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.http.auth.permission.authzen.paths", "/open/*")
            .overrideConfigKey("quarkus.http.auth.permission.authzen.policy", "authzen");

    @Test
    void deniesWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/open/42").then().statusCode(403);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }

    @Path("/open")
    public static class OpenResource {

        @GET
        @Path("/{id}")
        public String read() {
            return "read";
        }
    }
}
