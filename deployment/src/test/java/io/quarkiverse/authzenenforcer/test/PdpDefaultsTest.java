package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.quarkiverse.authzenenforcer.runtime.AuthZenEnforcerConfig;
import io.quarkus.test.QuarkusExtensionTest;

/** Without PDP settings, the client keeps the defaults of authzen-enforcer and discovers the endpoints. */
class PdpDefaultsTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)));

    @Inject
    AuthZenEnforcerConfig config;

    @Test
    void keepsTheDefaultsOfTheClient() {
        AuthZenEnforcerConfig.PdpConfig pdp = config.pdp();

        assertEquals(AuthZenClient.Builder.DEFAULT_CONNECT_TIMEOUT, pdp.connectTimeout());
        assertEquals(AuthZenClient.Builder.DEFAULT_REQUEST_TIMEOUT, pdp.requestTimeout());
        assertEquals(AuthZenClient.Builder.DEFAULT_MAX_RETRIES, pdp.maxRetries());
        assertTrue(pdp.discovery());
    }

    @Test
    void asksForTheMetadataBeforeTheFirstEvaluation() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(List.of("/.well-known/authzen-configuration", "/access/v1/evaluation"), FakePdp.paths());
    }
}
