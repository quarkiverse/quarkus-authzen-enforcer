package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.quarkus.test.QuarkusExtensionTest;

/** Two sources of the PEP's credential stop the application at startup. */
class OidcClientWithCredentialProviderTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withOidcClient(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, PepCredentials.class, FakePdp.class,
                    TestApp.class))),
            "quarkus.oidc-client")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.enabled", "true")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.oidc-client.enabled=true and a CredentialProvider bean both supply"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    @Singleton
    public static class PepCredentials implements CredentialProvider {

        @Override
        public AccessCredential getCredential() {
            return AccessCredential.bearer("pep-token");
        }
    }
}
