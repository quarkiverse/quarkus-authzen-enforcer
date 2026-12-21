package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** An id length limit that is not positive stops the application at startup. */
class InvalidMaxIdLengthTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.max-id-length", "0")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.resource.max-id-length must be positive, not 0"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
