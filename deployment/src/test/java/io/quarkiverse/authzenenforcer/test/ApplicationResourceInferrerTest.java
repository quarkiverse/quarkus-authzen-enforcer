package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.ResourceInferrer;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** The application's own resource inferrer replaces the one of the configuration. */
class ApplicationResourceInferrerTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, Inferrers.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.type-names.documents", "from-the-configuration");

    @Test
    void usesTheApplicationInferrer() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "from-the-application").put("id", "42"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Singleton
    public static class Inferrers {

        @Produces
        @Singleton
        ResourceInferrer resources() {
            return ResourceInferrer.builder().typeName("documents", "from-the-application").build();
        }
    }
}
