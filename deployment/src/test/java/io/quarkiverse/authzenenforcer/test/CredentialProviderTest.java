package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.quarkus.test.QuarkusExtensionTest;

class CredentialProviderTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, PepCredentials.class, FakePdp.class,
                    TestApp.class)));

    @Test
    void sendsTheCredentialOfTheApplicationsProvider() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(1, FakePdp.requests().size());
        assertEquals("Bearer pep-token", FakePdp.requests().get(0).authorization());
    }

    @Singleton
    public static class PepCredentials implements CredentialProvider {

        @Override
        public AccessCredential getCredential() {
            return AccessCredential.bearer("pep-token");
        }
    }
}
