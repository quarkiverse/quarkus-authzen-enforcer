package io.quarkiverse.authzenenforcer.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class PolicyEnforcerKeysTest {

    @Test
    void findsThePropertiesOfTheDefaultAndOfNamedTenants() {
        assertEquals(
                List.of("quarkus.keycloak.\"tenant.b\".policy-enforcer.paths.a.name",
                        "quarkus.keycloak.policy-enforcer.enabled",
                        "quarkus.keycloak.tenant-a.policy-enforcer.paths.a.name"),
                PolicyEnforcerKeys.in(List.of("quarkus.keycloak.tenant-a.policy-enforcer.paths.a.name",
                        "quarkus.keycloak.policy-enforcer.enabled",
                        "quarkus.keycloak.\"tenant.b\".policy-enforcer.paths.a.name",
                        "quarkus.keycloak.policy-enforcer.enabled")));
    }

    // SmallRye Config lists an unmapped environment variable twice: as it is, and as a guess of its property
    @Test
    void findsAnEnvironmentVariableOnce() {
        assertEquals(
                List.of("QUARKUS_KEYCLOAK_POLICY_ENFORCER_PATHS_A_NAME",
                        "QUARKUS_KEYCLOAK_TENANT_A_POLICY_ENFORCER_PATHS_A_NAME"),
                PolicyEnforcerKeys.in(List.of("QUARKUS_KEYCLOAK_POLICY_ENFORCER_PATHS_A_NAME",
                        "quarkus.keycloak.policy.enforcer.paths.a.name",
                        "QUARKUS_KEYCLOAK_TENANT_A_POLICY_ENFORCER_PATHS_A_NAME",
                        "quarkus.keycloak.tenant.a.policy.enforcer.paths.a.name")));
    }

    @Test
    void ignoresOtherProperties() {
        assertEquals(List.of(),
                PolicyEnforcerKeys.in(List.of("quarkus.keycloak.devservices.enabled",
                        "quarkus.keycloak.admin-client.server-url", "QUARKUS_KEYCLOAK_DEVSERVICES_ENABLED",
                        "acme.keycloak.policy-enforcer.enabled", "%dev.quarkus.keycloak.policy-enforcer.enabled")));
    }
}
