package io.quarkiverse.authzenenforcer.runtime;

import java.security.Principal;
import java.util.Map;
import java.util.Optional;

import io.quarkus.security.identity.SecurityIdentity;

/**
 * Gets the claims of the caller, from which the subject is inferred: the claims of a JWT principal (Quarkus OIDC,
 * SmallRye JWT), and otherwise only {@code sub}, set to the name of the principal.
 */
final class CallerClaims {

    private static final String SUBJECT_CLAIM = "sub";

    private static final boolean JWT = present("org.eclipse.microprofile.jwt.JsonWebToken");

    private CallerClaims() {
    }

    /**
     * Gets the claims.
     *
     * @param identity the identity of the caller, or {@code null}
     * @return the claims, with JSON-compatible values, or empty if the caller is anonymous
     */
    static Optional<Map<String, Object>> of(SecurityIdentity identity) {
        if (identity == null || identity.isAnonymous()) {
            return Optional.empty();
        }
        Principal principal = identity.getPrincipal();
        if (JWT) {
            Map<String, Object> claims = JwtClaims.of(principal);
            if (claims != null) {
                return Optional.of(claims);
            }
        }
        String name = principal == null ? null : principal.getName();
        return name == null || name.isEmpty() ? Optional.empty() : Optional.of(Map.of(SUBJECT_CLAIM, name));
    }

    private static boolean present(String className) {
        try {
            Class.forName(className, false, CallerClaims.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
