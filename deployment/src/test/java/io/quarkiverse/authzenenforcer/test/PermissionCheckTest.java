package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * With permission checks enabled, the PDP answers {@code @PermissionsAllowed}: the name of the permission is the id of
 * the resource, and every action must be permitted.
 */
class PermissionCheckTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(PermissionResource.class, DocumentPermission.class, SingleAttemptClient.class,
                            FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.security.users.embedded.roles.alice", "reader")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.property", "roles")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.resource-type", "document")
            .overrideConfigKey("quarkus.authzen-enforcer.resource.max-id-length", "12");

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "read", "reactive" })
    void asksThePdpAboutOneAction(String path) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/" + path).then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals(new JsonObject().put("type", "document").put("id", "handbook"), request.getJsonObject("resource"));
        assertEquals("read", request.getJsonObject("action").getString("name"));
        JsonObject subject = request.getJsonObject("subject");
        assertEquals("alice", subject.getString("id"));
        assertEquals(new JsonArray().add("reader"), subject.getJsonObject("properties").getJsonArray("roles"));
    }

    @Test
    void asksAboutSeveralActionsInOneRequestThatAllMustPermit() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/edit").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals(new JsonObject().put("type", "document").put("id", "handbook"), request.getJsonObject("resource"));
        assertEquals(List.of("read", "update"), request.getJsonArray("evaluations").stream()
                .map(item -> ((JsonObject) item).getJsonObject("action").getString("name")).toList());
        assertEquals("deny_on_first_deny", request.getJsonObject("options").getString("evaluations_semantic"));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "forbidden, 403",
            "denied, 403",
            "unavailable, 403",
            "unavailable-reactive, 403",
    })
    void deniesWhatThePdpDoesNotPermit(String path, int status) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/" + path).then().statusCode(status);

        assertEquals(1, FakePdp.requests().size());
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "without-action, 403",
            "archive, 200",
            "purge, 403",
    })
    void doesNotAskThePdpAboutAPermissionWithoutActionOrOfAPermissionChecker(String path, int status) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/" + path).then().statusCode(status);

        assertEquals(0, FakePdp.requests().size());
    }

    @Test
    void asksAboutAPermissionOfTheApplicationByItsName() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "document").put("id", "42"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    // A name from the request gets the checks of a path parameter of a route
    @ParameterizedTest(name = "{0}")
    @CsvSource({ "a%0Ab", "1234567890123", "%20" })
    void deniesANameThatIsNotAValidIdWithoutAskingThePdp(String id) {
        FakePdp.clear();

        given().urlEncodingEnabled(false).header("Authorization", TestApp.ALICE).get("/permissions/documents/" + id)
                .then().statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }

    @Test
    void challengesAnAnonymousCallerWithoutAskingThePdp() {
        FakePdp.clear();

        given().get("/permissions/read").then().statusCode(401);

        assertEquals(0, FakePdp.requests().size());
    }
}
