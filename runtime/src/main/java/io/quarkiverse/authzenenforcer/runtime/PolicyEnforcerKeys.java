package io.quarkiverse.authzenenforcer.runtime;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

/**
 * Finds the {@code quarkus.keycloak.policy-enforcer.*} configuration of {@code quarkus-keycloak-authorization} among the
 * names of the configured properties.
 */
final class PolicyEnforcerKeys {

    // Of the default tenant, or quarkus.keycloak.<tenant>.policy-enforcer.* of a named one, whose name may be quoted
    private static final Pattern PROPERTY = Pattern
            .compile("quarkus\\.keycloak\\.(?:(?:\"[^\"]+\"|[^.\"]+)\\.)?policy-enforcer\\..+");

    // An environment variable is listed under its own name: no mapping of the application knows the property
    private static final Pattern ENVIRONMENT_VARIABLE = Pattern.compile("QUARKUS_KEYCLOAK_(?:.+_)?POLICY_ENFORCER_.+");

    private PolicyEnforcerKeys() {
    }

    /**
     * Returns the names that configure the policy enforcer.
     *
     * @param propertyNames the names of all configured properties
     * @return the matching names, sorted and without duplicates
     */
    static List<String> in(Iterable<String> propertyNames) {
        return StreamSupport.stream(propertyNames.spliterator(), false)
                .filter(name -> PROPERTY.matcher(name).matches() || ENVIRONMENT_VARIABLE.matcher(name).matches())
                .distinct()
                .sorted()
                .toList();
    }
}
