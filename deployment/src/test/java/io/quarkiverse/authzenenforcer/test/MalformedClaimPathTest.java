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
            .assertException(error -> {
                Throwable cause = error;
                while (cause != null && !(cause instanceof IllegalStateException
                        && cause.getMessage().contains("quarkus.authzen-enforcer.subject.properties.\"roles\""))) {
                    cause = cause.getCause();
                }
                if (cause == null) {
                    fail("expected the malformed claim path to be named, got " + error);
                }
            });

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
