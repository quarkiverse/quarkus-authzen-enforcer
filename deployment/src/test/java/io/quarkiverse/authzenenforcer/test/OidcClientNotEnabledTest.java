package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/**
 * An OIDC client of the application may serve another audience: without the opt-in its token does not go to the PDP.
 */
class OidcClientNotEnabledTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withOidcClient(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class))),
            "quarkus.oidc-client");

    @Test
    void sendsNoCredential() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
        assertNull(FakePdp.requests().get(0).authorization());
    }
}
