package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A collection type with surrounding whitespace stops the application at startup. */
class InvalidCollectionTypeTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.collection-type", " set")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.resource.collection-type must not be blank"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
