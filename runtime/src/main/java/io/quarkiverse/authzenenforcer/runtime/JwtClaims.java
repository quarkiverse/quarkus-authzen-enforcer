package io.quarkiverse.authzenenforcer.runtime;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.json.JsonNumber;
import jakarta.json.JsonString;
import jakarta.json.JsonStructure;
import jakarta.json.JsonValue;

import org.eclipse.microprofile.jwt.Claims;
import org.eclipse.microprofile.jwt.JsonWebToken;

/**
 * The claims of a JWT principal, with JSON-compatible values. A class of its own, so that {@link CallerClaims} loads
 * without the MicroProfile JWT API.
 *
 * <p>
 * The {@code raw_token} claim, the token itself, is never copied: the PEP must not pass the caller's token on.
 */
final class JwtClaims {

    private JwtClaims() {
    }

    /**
     * Copies the claims of a JWT principal.
     *
     * @param principal the principal
     * @return the claims, or {@code null} if the principal is not a JWT
     */
    static Map<String, Object> of(Principal principal) {
        if (!(principal instanceof JsonWebToken jwt)) {
            return null;
        }
        Map<String, Object> claims = new LinkedHashMap<>();
        Set<String> names = jwt.getClaimNames();
        if (names == null) {
            return claims;
        }
        for (String name : names) {
            if (name == null || Claims.raw_token.name().equals(name)) {
                continue;
            }
            Object value = json(jwt.getClaim(name));
            if (value != null) {
                claims.put(name, value);
            }
        }
        return claims;
    }

    private static Object json(Object value) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        // JsonObject is a Map and JsonArray a List: they take the branches below
        if (value instanceof JsonValue json && !(value instanceof JsonStructure)) {
            return scalar(json);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> object = new LinkedHashMap<>();
            map.forEach((name, member) -> {
                Object converted = json(member);
                if (name instanceof String key && converted != null) {
                    object.put(key, converted);
                }
            });
            return object;
        }
        if (value instanceof Collection<?> collection) {
            List<Object> array = new ArrayList<>();
            for (Object element : collection) {
                Object converted = json(element);
                if (converted != null) {
                    array.add(converted);
                }
            }
            return array;
        }
        return null;
    }

    private static Object scalar(JsonValue value) {
        return switch (value.getValueType()) {
            case STRING -> ((JsonString) value).getString();
            case NUMBER -> {
                JsonNumber number = (JsonNumber) value;
                yield number.isIntegral() ? number.bigIntegerValue() : number.bigDecimalValue();
            }
            case TRUE -> Boolean.TRUE;
            case FALSE -> Boolean.FALSE;
            default -> null;
        };
    }
}
