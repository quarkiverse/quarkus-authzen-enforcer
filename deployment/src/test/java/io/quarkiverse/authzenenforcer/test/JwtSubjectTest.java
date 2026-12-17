package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.RequestInferrer;
import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.jwt.build.Jwt;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/** The subject comes from the claims of a JWT principal; the raw token never reaches the PDP. */
class JwtSubjectTest {

    private static final String ISSUER = "https://issuer.test";
    // The test class loads twice (JUnit, Quarkus): both copies must sign and verify with one key pair
    private static final String PUBLIC_KEY = FakeKeys.publicKey();

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, EnforcerWithProperties.class,
                    FakeKeys.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("mp.jwt.verify.publickey", PUBLIC_KEY)
            .overrideConfigKey("mp.jwt.verify.issuer", ISSUER);

    @Test
    void takesTheSubjectFromTheClaimsOfTheToken() {
        FakePdp.clear();
        String token = Jwt.issuer(ISSUER)
                .subject("u-123")
                .upn("alice@example.com")
                .claim("realm_access", Map.of("roles", List.of("reader", "writer")))
                .claim("level", 3)
                .sign(FakeKeys.privateKey());

        given().auth().oauth2(token).get("/documents/42").then().statusCode(200);

        JsonObject subject = FakePdp.onlyRequest().getJsonObject("subject");
        assertEquals("user", subject.getString("type"));
        assertEquals("u-123", subject.getString("id"));
        JsonObject properties = subject.getJsonObject("properties");
        assertEquals(new JsonArray().add("reader").add("writer"), properties.getJsonArray("roles"));
        assertEquals(3, properties.getInteger("level"));
        assertFalse(properties.containsKey("raw"), properties.encode());
        assertFalse(FakePdp.bodies().get(0).contains(token), "the token reached the PDP");
    }

    @Singleton
    public static class EnforcerWithProperties {

        @Produces
        @Singleton
        Enforcer enforcer(@ConfigProperty(name = "quarkus.authzen-enforcer.pdp-url") String pdpUrl) {
            SubjectResolver subjects = SubjectResolver.claims()
                    .property("roles", "realm_access", "roles")
                    .property("level", "level")
                    .property("raw", "raw_token")
                    .build();
            return Enforcer.builder(AuthZenClient.builder().pdpUrl(pdpUrl).build())
                    .inferrer(RequestInferrer.builder().subjectResolver(subjects).build())
                    .build();
        }
    }

    /** One RSA key pair for both copies of the test class, kept in the system properties. */
    static final class FakeKeys {

        private static final String PRIVATE = FakeKeys.class.getName() + ".private";
        private static final String PUBLIC = FakeKeys.class.getName() + ".public";

        private FakeKeys() {
        }

        static synchronized String publicKey() {
            if (System.getProperty(PUBLIC) == null) {
                try {
                    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                    generator.initialize(2048);
                    KeyPair pair = generator.generateKeyPair();
                    System.setProperty(PRIVATE, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
                    System.setProperty(PUBLIC, Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
                } catch (GeneralSecurityException e) {
                    throw new IllegalStateException(e);
                }
            }
            return System.getProperty(PUBLIC);
        }

        static PrivateKey privateKey() {
            publicKey();
            try {
                byte[] encoded = Base64.getDecoder().decode(System.getProperty(PRIVATE));
                return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(encoded));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
