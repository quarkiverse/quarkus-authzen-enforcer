package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.client.AuthZenClient;
import io.quarkus.test.QuarkusExtensionTest;

/** An AuthZenClient bean of the application replaces the one of the extension. */
class ApplicationClientTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, ClientProducer.class, FakePdp.class,
                    TestApp.class)));

    @Test
    void usesTheApplicationsClient() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
        assertEquals("Bearer from-the-application", FakePdp.requests().get(0).authorization());
    }

    @Singleton
    public static class ClientProducer {

        @Produces
        @Singleton
        AuthZenClient client(@ConfigProperty(name = "quarkus.authzen-enforcer.pdp.url") String pdpUrl) {
            return AuthZenClient.builder().pdpUrl(pdpUrl)
                    .credentials(() -> AccessCredential.bearer("from-the-application"))
                    .build();
        }
    }
}
