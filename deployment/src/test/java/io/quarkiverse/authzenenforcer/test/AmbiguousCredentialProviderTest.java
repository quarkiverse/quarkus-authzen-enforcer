package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import jakarta.enterprise.inject.AmbiguousResolutionException;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.quarkus.test.QuarkusExtensionTest;

/** Two credential providers must fail the application, not leave the PEP without a credential. */
class AmbiguousCredentialProviderTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, First.class, Second.class,
                    FakePdp.class, TestApp.class)))
            .assertException(error -> {
                Throwable cause = error;
                while (cause != null && !(cause instanceof AmbiguousResolutionException)) {
                    cause = cause.getCause();
                }
                if (cause == null) {
                    fail("expected an AmbiguousResolutionException, got " + error);
                }
            });

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    @Singleton
    public static class First implements CredentialProvider {

        @Override
        public AccessCredential getCredential() {
            return AccessCredential.bearer("first");
        }
    }

    @Singleton
    public static class Second implements CredentialProvider {

        @Override
        public AccessCredential getCredential() {
            return AccessCredential.bearer("second");
        }
    }
}
