package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A name that names no OIDC client stops the application at startup, rather than its first request. */
class UnknownOidcClientTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withOidcClient(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class))),
            "quarkus.oidc-client.pdp")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.oidc-client.name", "pdq")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.oidc-client.name=pdq names no OIDC client"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
