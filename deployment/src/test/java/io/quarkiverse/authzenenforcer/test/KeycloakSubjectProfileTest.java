package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/** The Keycloak profile maps roles and groups, recognizes service accounts, and takes added properties. */
class KeycloakSubjectProfileTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestTokens.verifiedBy(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class,
                    TestTokens.class))))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.profile", "keycloak")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.acr", "acr");

    @Test
    void mapsTheRolesAndGroupsOfAUser() {
        FakePdp.clear();
        String token = TestTokens.sign(TestTokens.claims()
                .subject("u-1")
                .claim("realm_access", Map.of("roles", List.of("reader")))
                .claim("resource_access", Map.of("docs", Map.of("roles", List.of("editor"))))
                .groups("staff")
                .claim("acr", "2"));

        given().auth().oauth2(token).get("/documents/42").then().statusCode(200);

        JsonObject subject = FakePdp.onlyRequest().getJsonObject("subject");
        assertEquals("user", subject.getString("type"));
        assertEquals("u-1", subject.getString("id"));
        JsonObject properties = subject.getJsonObject("properties");
        assertEquals(new JsonArray().add("reader"), properties.getJsonArray("roles"));
        assertEquals(new JsonObject().put("docs", new JsonObject().put("roles", new JsonArray().add("editor"))),
                properties.getJsonObject("client_roles"));
        assertEquals(new JsonArray().add("staff"), properties.getJsonArray("groups"));
        assertEquals("2", properties.getString("acr"));
    }

    @Test
    void givesAServiceAccountTheTypeClient() {
        FakePdp.clear();
        String token = TestTokens.sign(TestTokens.claims().subject("sa-1").claim("client_id", "billing"));

        given().auth().oauth2(token).get("/documents/42").then().statusCode(200);

        JsonObject subject = FakePdp.onlyRequest().getJsonObject("subject");
        assertEquals("client", subject.getString("type"));
        assertEquals("sa-1", subject.getString("id"));
    }
}
