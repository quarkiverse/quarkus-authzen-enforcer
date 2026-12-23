package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** The PEP's token comes from the OIDC client of the configured name; the default client has no configuration. */
class NamedOidcClientTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withOidcClient(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class))),
            "quarkus.oidc-client.pdp")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.name", "pdp");

    @Test
    void sendsTheTokenOfTheNamedClient() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
        String authorization = FakePdp.requests().get(0).authorization();
        assertTrue(authorization.startsWith("Bearer oidc-token-"), authorization);
    }
}
