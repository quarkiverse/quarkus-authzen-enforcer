package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** With an anonymous subject configured, the PDP decides for callers that are not authenticated. */
class AnonymousSubjectTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.anonymous.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.anonymous.type", "guest")
            .overrideConfigKey("quarkus.authzen-enforcer.anonymous.id", "visitor");

    @Test
    void asksThePdpWithTheAnonymousSubject() {
        FakePdp.clear();

        given().get("/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "guest").put("id", "visitor"),
                FakePdp.onlyRequest().getJsonObject("subject"));
    }

    @Test
    void challengesAnAnonymousCallerThatThePdpDenies() {
        FakePdp.clear();

        given().get("/documents/denied").then().statusCode(401);

        assertEquals("visitor", FakePdp.onlyRequest().getJsonObject("subject").getString("id"));
    }

    @Test
    void keepsTheSubjectOfAnAuthenticatedCaller() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "user").put("id", "alice"),
                FakePdp.onlyRequest().getJsonObject("subject"));
    }
}
