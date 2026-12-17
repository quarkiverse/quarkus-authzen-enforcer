package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** The application's own subject resolver replaces the one of the configuration. */
class ApplicationSubjectResolverTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, Resolvers.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.type", "from-the-configuration");

    @Test
    void usesTheApplicationResolver() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "from-the-application").put("id", "alice"),
                FakePdp.onlyRequest().getJsonObject("subject"));
    }

    @Singleton
    public static class Resolvers {

        @Produces
        @Singleton
        SubjectResolver subjects() {
            return SubjectResolver.claims().type("from-the-application").build();
        }
    }
}
