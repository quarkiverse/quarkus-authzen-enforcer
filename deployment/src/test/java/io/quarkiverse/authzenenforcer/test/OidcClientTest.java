package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** The PEP authenticates to the PDP with a token of the default OIDC client, which it caches and renews on a 401. */
class OidcClientTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withOidcClient(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class))),
            "quarkus.oidc-client")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.enabled", "true");

    @Test
    void sendsTheTokenOfTheOidcClientAndReusesIt() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);
        given().header("Authorization", TestApp.ALICE).get("/documents/43").then().statusCode(200);

        List<FakePdp.Request> requests = FakePdp.requests();
        assertEquals(2, requests.size());
        assertTrue(requests.get(0).authorization().startsWith("Bearer oidc-token-"), requests.get(0).authorization());
        assertEquals(requests.get(0).authorization(), requests.get(1).authorization());
        assertTrue(tokenRequests() <= 1, FakePdp.paths().toString());
    }

    @Test
    void requestsANewTokenWhenThePdpRejectsTheCurrentOne() {
        // A token for the first request, whichever test ran first
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/rejected").then().statusCode(403);

        List<FakePdp.Request> requests = FakePdp.requests();
        assertEquals(2, requests.size());
        assertTrue(requests.get(1).authorization().startsWith("Bearer oidc-token-"), requests.get(1).authorization());
        assertNotEquals(requests.get(0).authorization(), requests.get(1).authorization());
        assertEquals(1, tokenRequests());
    }

    private static long tokenRequests() {
        return FakePdp.paths().stream().filter(FakePdp.TOKEN_PATH::equals).count();
    }
}
