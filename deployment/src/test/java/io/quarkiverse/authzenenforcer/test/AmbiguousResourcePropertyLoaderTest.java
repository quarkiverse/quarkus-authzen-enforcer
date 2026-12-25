package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.LoadedProperties;
import io.github.authzenenforcer.core.enforce.RequestDescription;
import io.github.authzenenforcer.core.enforce.ResourcePropertyLoader;
import io.github.authzenenforcer.core.model.EvaluationRequest;
import io.quarkus.test.QuarkusExtensionTest;

/** Two beans of the type must fail the application, not leave it to chance which one is used. */
class AmbiguousResourcePropertyLoaderTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, First.class, Second.class,
                    FakePdp.class, TestApp.class)))
            .assertException(error -> StartupFailures.expect(error,
                    "The application declares more than one ResourcePropertyLoader bean"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    @Singleton
    public static class First implements ResourcePropertyLoader {

        @Override
        public LoadedProperties load(EvaluationRequest evaluation, RequestDescription request) {
            return LoadedProperties.none();
        }
    }

    @Singleton
    public static class Second implements ResourcePropertyLoader {

        @Override
        public LoadedProperties load(EvaluationRequest evaluation, RequestDescription request) {
            return LoadedProperties.none();
        }
    }
}
