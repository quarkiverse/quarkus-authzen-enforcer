package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.github.authzenenforcer.core.enforce.LoadedProperties;
import io.github.authzenenforcer.core.enforce.RequestDescription;
import io.github.authzenenforcer.core.enforce.ResourcePropertyLoader;
import io.github.authzenenforcer.core.event.CallCompleted;
import io.github.authzenenforcer.core.event.EnforcementCompleted;
import io.github.authzenenforcer.core.model.EvaluationRequest;
import io.github.authzenenforcer.core.spi.PepListener;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/**
 * The reserve enforcer uses the application's action mapper, resource property loader and listeners, and keeps the
 * configuration: here, the roles.
 */
class ApplicationSpiBeansTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, ViewActions.class, Owners.class,
                    FirstListener.class, SecondListener.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.security.users.embedded.roles.alice", "reader")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.property", "roles");

    @Inject
    FirstListener first;

    @Inject
    SecondListener second;

    @Test
    void asksWithTheApplicationsActionAndPropertiesAndTheConfiguredRoles() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("view", request.getJsonObject("action").getString("name"));
        assertEquals("alice", request.getJsonObject("resource").getJsonObject("properties").getString("owner"));
        assertEquals(List.of("reader"),
                request.getJsonObject("subject").getJsonObject("properties").getJsonArray("roles").getList());
    }

    @Test
    void reportsToEveryListenerTheEventsOfTheClientAndOfTheEnforcer() throws InterruptedException {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        for (RecordingListener listener : List.of(first, second)) {
            assertTrue(listener.calls.await(WAIT.toMillis(), TimeUnit.MILLISECONDS), "no call event");
            assertTrue(listener.enforcements.await(WAIT.toMillis(), TimeUnit.MILLISECONDS), "no enforcement event");
        }
    }

    @Singleton
    public static class ViewActions implements ActionMapper {

        private final ActionMapper actions = ActionMapper.builder().map("GET", "view", "browse").build();

        @Override
        public Optional<String> action(String method, boolean collection) {
            return actions.action(method, collection);
        }
    }

    @Singleton
    public static class Owners implements ResourcePropertyLoader {

        @Override
        public LoadedProperties load(EvaluationRequest evaluation, RequestDescription request) {
            return LoadedProperties.of(Map.of("owner", "alice"));
        }
    }

    abstract static class RecordingListener implements PepListener {

        private final CountDownLatch calls = new CountDownLatch(1);
        private final CountDownLatch enforcements = new CountDownLatch(1);

        @Override
        public void onCallCompleted(CallCompleted<?, ?> event) {
            calls.countDown();
        }

        @Override
        public void onEnforcementCompleted(EnforcementCompleted event) {
            enforcements.countDown();
        }
    }

    @Singleton
    public static class FirstListener extends RecordingListener {
    }

    @Singleton
    public static class SecondListener extends RecordingListener {
    }
}
