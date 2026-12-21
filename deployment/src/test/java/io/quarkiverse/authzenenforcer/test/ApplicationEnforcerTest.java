package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.RequestInferrer;
import io.github.authzenenforcer.core.enforce.ResourceInferrer;
import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** The application's own enforcer replaces the extension's: here one whose action mapper maps OPTIONS. */
class ApplicationEnforcerTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DescriberResource.class, Enforcers.class, FakePdp.class,
                    TestApp.class)));

    @BeforeEach
    void clear() {
        FakePdp.clear();
        System.clearProperty(DescriberResource.CALLS);
    }

    @Test
    void asksThePdpAboutAnOptionsResourceMethodWithTheMappedAction() {
        given().header("Authorization", TestApp.ALICE).options("/describers/7").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("describe", request.getJsonObject("action").getString("name"));
        assertEquals(new JsonObject().put("type", "describers").put("id", "7"), request.getJsonObject("resource"));
        assertEquals(1, Integer.getInteger(DescriberResource.CALLS, 0));
    }

    @Test
    void aDenyOfThePdpKeepsTheOptionsResourceMethodFromRunning() {
        given().header("Authorization", TestApp.ALICE).options("/describers/denied").then().statusCode(403);

        assertEquals("describe", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
        assertEquals(0, Integer.getInteger(DescriberResource.CALLS, 0));
    }

    @Singleton
    public static class Enforcers {

        @Produces
        @Singleton
        Enforcer enforcer(AuthZenClient client, SubjectResolver subjects, ResourceInferrer resources) {
            ActionMapper actions = ActionMapper.builder().map("OPTIONS", "describe").build();
            return Enforcer.builder(client)
                    .inferrer(RequestInferrer.builder().actionMapper(actions).subjectResolver(subjects)
                            .resourceInferrer(resources).build())
                    .build();
        }
    }
}
