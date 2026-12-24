package io.quarkiverse.authzenenforcer.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.authzenenforcer.core.enforce.PermissionSpec;

class ExplicitValuesTest {

    @Test
    void takesAValueInBracesFromThePathParameterAndAnyOtherLiterally() {
        ExplicitValues values = ExplicitValues.of("cancel", config(Optional.of("cancel"), Optional.of("{id}"),
                Map.of("label", "{id}-draft", "parent", "{folder}"), Map.of("channel", "web")), 8);

        PermissionSpec spec = values.resolve(Map.of("id", "7", "folder", "f-1"));

        assertEquals(Optional.of("cancel"), spec.getAction());
        assertEquals(Optional.of("7"), spec.getResourceId());
        assertEquals(Map.of("label", "{id}-draft", "parent", "f-1"), spec.getResourceProperties());
        assertEquals(Map.of("channel", "web"), spec.getContext());
        assertEquals(Set.of("id", "folder"), values.variables());
    }

    @Test
    void refusesAPathParameterThatTheRequestDoesNotHave() {
        ExplicitValues values = ExplicitValues.of("cancel", config(Optional.empty(), Optional.of("{id}"), Map.of(),
                Map.of()), 8);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> values.resolve(Map.of()));

        assertEquals("the policy authzen:cancel uses the path parameter id, which the route does not have",
                e.getMessage());
    }

    @Test
    void refusesAnInvalidPathParameterThatNoValueUses() {
        ExplicitValues values = ExplicitValues.of("cancel", config(Optional.of("cancel"), Optional.of("order-1"),
                Map.of(), Map.of()), 8);

        assertEquals("path parameter tenant is empty", assertThrows(IllegalArgumentException.class,
                () -> values.resolve(Map.of("tenant", ""))).getMessage());
        assertEquals("path parameter tenant is longer than 8 characters", assertThrows(IllegalArgumentException.class,
                () -> values.resolve(Map.of("tenant", "123456789"))).getMessage());
        assertEquals("path parameter tenant contains a control character", assertThrows(
                IllegalArgumentException.class, () -> values.resolve(Map.of("tenant", "a\nb"))).getMessage());
    }

    @Test
    void refusesABlankOrPaddedValue() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> ExplicitValues.of("cancel",
                config(Optional.empty(), Optional.empty(), Map.of("status", " open"), Map.of()), 8));

        assertEquals("quarkus.authzen-enforcer.policies.cancel.resource-properties.\"status\" must not be blank or"
                + " start or end with whitespace", e.getMessage());
    }

    private static AuthZenEnforcerConfig.PolicyConfig config(Optional<String> action, Optional<String> resourceId,
            Map<String, String> resourceProperties, Map<String, String> context) {
        return new AuthZenEnforcerConfig.PolicyConfig() {
            @Override
            public Optional<String> action() {
                return action;
            }

            @Override
            public Optional<String> resourceType() {
                return Optional.empty();
            }

            @Override
            public Optional<String> resourceId() {
                return resourceId;
            }

            @Override
            public Map<String, String> resourceProperties() {
                return resourceProperties;
            }

            @Override
            public Map<String, String> context() {
                return context;
            }
        };
    }
}
