package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.quarkus.test.QuarkusExtensionTest;

/** Two beans of the type must fail the application, not leave it to chance which one is used. */
class AmbiguousRouteOverridesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, Beans.class, FakePdp.class,
                    TestApp.class)))
            .assertException(error -> StartupFailures.expect(error,
                    "The application declares more than one RouteOverrides bean"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    public static class Beans {

        @Produces
        @Singleton
        RouteOverrides first() {
            return RouteOverrides.none();
        }

        @Produces
        @Singleton
        RouteOverrides second() {
            return RouteOverrides.none();
        }
    }
}
