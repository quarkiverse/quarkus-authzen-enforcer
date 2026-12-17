package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/** The subject comes from the claims of a JWT principal as configured; the raw token never reaches the PDP. */
class JwtSubjectTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestTokens.verifiedBy(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class,
                    TestTokens.class))))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.id-claim", "upn")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.type", "employee")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.roles", "realm_access.roles")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.level", "level")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.raw", "raw_token");

    @Test
    void takesTheSubjectFromTheConfiguredClaims() {
        FakePdp.clear();
        String token = TestTokens.sign(TestTokens.claims()
                .subject("u-123")
                .upn("alice@example.com")
                .claim("realm_access", Map.of("roles", List.of("reader", "writer")))
                .claim("level", 3));

        given().auth().oauth2(token).get("/documents/42").then().statusCode(200);

        JsonObject subject = FakePdp.onlyRequest().getJsonObject("subject");
        assertEquals("employee", subject.getString("type"));
        assertEquals("alice@example.com", subject.getString("id"));
        JsonObject properties = subject.getJsonObject("properties");
        assertEquals(new JsonArray().add("reader").add("writer"), properties.getJsonArray("roles"));
        assertEquals(3, properties.getInteger("level"));
        assertFalse(properties.containsKey("raw"), properties.encode());
        assertFalse(FakePdp.bodies().get(0).contains(token), "the token reached the PDP");
    }

    @Test
    void deniesACallerWithoutTheIdClaimWithoutAskingThePdp() {
        FakePdp.clear();
        String token = TestTokens.sign(TestTokens.claims().subject("u-123").claim("level", 3));

        given().auth().oauth2(token).get("/documents/42").then().statusCode(403);

        assertEquals(List.of(), FakePdp.bodies());
    }
}
