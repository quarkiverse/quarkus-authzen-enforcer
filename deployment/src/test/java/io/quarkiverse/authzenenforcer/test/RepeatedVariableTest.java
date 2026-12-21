package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class RepeatedVariableTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(CommentResource.class, FakePdp.class, TestApp.class)));

    @BeforeEach
    void clear() {
        FakePdp.clear();
    }

    @Test
    void refusesARouteThatRepeatsAVariableNameWithoutAskingThePdp() {
        given().header("Authorization", TestApp.ALICE).get("/docs/mine/comments/victim").then().statusCode(403);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }
}
