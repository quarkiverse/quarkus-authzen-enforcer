package io.quarkiverse.authzenenforcer.it;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusIntegrationTest
@TestProfile(KeycloakInteropTest.Keycloak.class)
public class KeycloakInteropIT extends KeycloakInteropTest {
}
