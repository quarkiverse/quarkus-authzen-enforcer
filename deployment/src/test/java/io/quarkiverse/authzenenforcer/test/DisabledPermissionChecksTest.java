package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** Without the opt-in, the PDP answers no permission check, and the permission is not granted. */
class DisabledPermissionChecksTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(PermissionResource.class, DocumentPermission.class, FakePdp.class, TestApp.class)));

    @Test
    void doesNotAskThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/read").then().statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }
}
