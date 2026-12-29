package io.quarkiverse.authzenenforcer.it;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusIntegrationTest
@TestProfile(OpaInteropTest.Opa.class)
public class OpaInteropIT extends OpaInteropTest {
}
