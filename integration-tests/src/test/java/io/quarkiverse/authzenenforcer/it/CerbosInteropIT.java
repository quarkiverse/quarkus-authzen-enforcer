package io.quarkiverse.authzenenforcer.it;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusIntegrationTest
@TestProfile(CerbosInteropTest.Cerbos.class)
public class CerbosInteropIT extends CerbosInteropTest {
}
