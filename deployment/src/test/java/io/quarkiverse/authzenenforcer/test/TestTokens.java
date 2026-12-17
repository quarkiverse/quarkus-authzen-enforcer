package io.quarkiverse.authzenenforcer.test;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.jwt.build.Jwt;
import io.smallrye.jwt.build.JwtClaimsBuilder;

/**
 * Signs test tokens that SmallRye JWT accepts. The test classes load twice (JUnit, Quarkus), so the one RSA key
 * pair of both copies is kept in the system properties.
 */
final class TestTokens {

    static final String ISSUER = "https://issuer.test";

    private static final String PRIVATE = TestTokens.class.getName() + ".private";
    private static final String PUBLIC = TestTokens.class.getName() + ".public";

    private TestTokens() {
    }

    /** Configures SmallRye JWT to verify the tokens that {@link #sign} signs. */
    static QuarkusExtensionTest verifiedBy(QuarkusExtensionTest test) {
        return test
                .overrideConfigKey("mp.jwt.verify.publickey", publicKey())
                .overrideConfigKey("mp.jwt.verify.issuer", ISSUER);
    }

    /** Returns a builder of claims with the test issuer. */
    static JwtClaimsBuilder claims() {
        return Jwt.issuer(ISSUER);
    }

    static String sign(JwtClaimsBuilder claims) {
        return claims.sign(privateKey());
    }

    private static synchronized String publicKey() {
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

    private static PrivateKey privateKey() {
        publicKey();
        try {
            byte[] encoded = Base64.getDecoder().decode(System.getProperty(PRIVATE));
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
