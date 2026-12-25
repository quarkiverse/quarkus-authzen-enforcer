package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.LoadedProperties;
import io.github.authzenenforcer.core.enforce.RequestDescription;
import io.github.authzenenforcer.core.enforce.ResourcePropertyLoader;
import io.github.authzenenforcer.core.model.EvaluationRequest;
import io.quarkus.test.QuarkusExtensionTest;

/** A loader that does not answer within the property timeout denies the request, even with fail-open. */
class ResourcePropertyTimeoutTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, SilentLoader.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.property-timeout", "200ms")
            .overrideConfigKey("quarkus.authzen-enforcer.fail-open", "true");

    @Test
    void deniesWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(403);

        assertEquals(List.of(), FakePdp.bodies());
    }

    @Singleton
    public static class SilentLoader implements ResourcePropertyLoader {

        @Override
        public LoadedProperties load(EvaluationRequest evaluation, RequestDescription request) {
            throw new UnsupportedOperationException("asynchronous only");
        }

        @Override
        public CompletionStage<LoadedProperties> loadAsync(EvaluationRequest evaluation, RequestDescription request) {
            return new CompletableFuture<>();
        }
    }
}
