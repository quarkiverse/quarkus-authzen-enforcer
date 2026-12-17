package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A malformed claim path stops the application at startup, not at its first request. */
class MalformedClaimPathTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.roles", "realm_access..roles")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.subject.properties.\"roles\""));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
