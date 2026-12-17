package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** The roles of the security identity, with the configured prefix, go into the configured subject property. */
class CallerRolesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestTokens.verifiedBy(TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class,
                    TestTokens.class))))
            .overrideConfigKey("quarkus.security.users.embedded.roles.alice", "app-reader,app-writer,other")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.property", "cerbos.roles")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.prefix", "app-");

    @Test
    void writesTheRolesOfABasicAuthenticationUser() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        JsonObject properties = FakePdp.onlyRequest().getJsonObject("subject").getJsonObject("properties");
        assertEquals(Set.of("reader", "writer"), roles(properties));
    }

    @Test
    void aClaimOfTheTokenCannotPoseAsRoles() {
        FakePdp.clear();
        // SmallRye JWT grants the groups as roles
        String token = TestTokens.sign(TestTokens.claims()
                .subject("u-1")
                .groups("app-reader")
                .claim("quarkus.authzen-enforcer.granted-roles", List.of("app-admin"))
                .claim("cerbos.roles", List.of("app-admin")));

        given().auth().oauth2(token).get("/documents/42").then().statusCode(200);

        JsonObject properties = FakePdp.onlyRequest().getJsonObject("subject").getJsonObject("properties");
        assertEquals(Set.of("reader"), roles(properties));
    }

    private static Set<String> roles(JsonObject properties) {
        // The roles of an identity are a set: their order carries no meaning
        return properties.getJsonArray("cerbos.roles").stream().map(String.class::cast).collect(Collectors.toSet());
    }
}
