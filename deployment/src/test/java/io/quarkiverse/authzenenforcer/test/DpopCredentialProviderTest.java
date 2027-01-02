package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;

import jakarta.inject.Singleton;

import org.jose4j.jws.JsonWebSignature;
import org.jose4j.lang.JoseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.github.authzenenforcer.core.auth.DpopSigner;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/**
 * A {@link CredentialProvider} bean with a DPoP credential: every request to the PDP carries the token and a proof of
 * its own, signed with the key of the bean, and is repeated once with the nonce that the PDP asks for.
 */
class DpopCredentialProviderTest {

    private static final String TOKEN = "dpop-bound-token";

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, PepCredentials.class, FakePdp.class,
                    TestApp.class)));

    @BeforeEach
    void clear() {
        FakePdp.clear();
    }

    @Test
    void sendsAProofOfItsOwnWithEveryRequest() throws Exception {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        List<FakePdp.Request> requests = FakePdp.requests();
        assertEquals(2, requests.size());
        assertNotEquals(verifiedClaims(requests.get(0)).getString("jti"),
                verifiedClaims(requests.get(1)).getString("jti"));
    }

    @Test
    void repeatsARequestWithTheNonceOfThePdp() throws Exception {
        given().header("Authorization", TestApp.ALICE).get("/documents/nonce").then().statusCode(200);

        List<FakePdp.Request> requests = FakePdp.requests();
        assertEquals(2, requests.size());
        assertEquals(requests.get(0).body(), requests.get(1).body());
        JsonObject refused = verifiedClaims(requests.get(0));
        JsonObject repeated = verifiedClaims(requests.get(1));
        assertTrue(refused.getString("nonce") == null, refused::encode);
        assertEquals(FakePdp.NONCE, repeated.getString("nonce"));
        assertNotEquals(refused.getString("jti"), repeated.getString("jti"));
    }

    // The claims of the proof, after checking it as a PDP does (RFC 9449 section 4.3)
    private static JsonObject verifiedClaims(FakePdp.Request request) throws GeneralSecurityException, JoseException {
        assertEquals("DPoP " + TOKEN, request.authorization());
        JsonWebSignature proof = new JsonWebSignature();
        proof.setCompactSerialization(request.dpop());
        assertEquals("dpop+jwt", proof.getHeader("typ"));
        assertEquals("ES256", proof.getAlgorithmHeaderValue());
        proof.setKey(proof.getJwkHeader().getKey());
        assertTrue(proof.verifySignature());
        JsonObject claims = new JsonObject(proof.getPayload());
        assertEquals("POST", claims.getString("htm"));
        assertEquals(FakePdp.url() + "/access/v1/evaluation", claims.getString("htu"));
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(TOKEN.getBytes(StandardCharsets.US_ASCII));
        assertEquals(Base64.getUrlEncoder().withoutPadding().encodeToString(hash), claims.getString("ath"));
        return claims;
    }

    @Singleton
    public static class PepCredentials implements CredentialProvider {

        private final AccessCredential credential;

        PepCredentials() throws GeneralSecurityException {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            credential = AccessCredential.dpop(TOKEN, DpopSigner.of(generator.generateKeyPair()));
        }

        @Override
        public AccessCredential getCredential() {
            return credential;
        }
    }
}
