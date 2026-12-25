package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import java.util.Optional;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.quarkus.test.QuarkusExtensionTest;

/** Two beans of the type must fail the application, not leave it to chance which one is used. */
class AmbiguousActionMapperTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, First.class, Second.class,
                    FakePdp.class, TestApp.class)))
            .assertException(error -> StartupFailures.expect(error,
                    "The application declares more than one ActionMapper bean"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    @Singleton
    public static class First implements ActionMapper {

        @Override
        public Optional<String> action(String method, boolean collection) {
            return Optional.of("read");
        }
    }

    @Singleton
    public static class Second implements ActionMapper {

        @Override
        public Optional<String> action(String method, boolean collection) {
            return Optional.of("read");
        }
    }
}
