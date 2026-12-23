package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** The opt-in with the OIDC client extension disabled stops the application, rather than sending no credential. */
class DisabledOidcClientExtensionTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.oidc-client.enabled", "false")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.enabled", "true")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.oidc-client.enabled=true needs the Quarkus OIDC client"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
