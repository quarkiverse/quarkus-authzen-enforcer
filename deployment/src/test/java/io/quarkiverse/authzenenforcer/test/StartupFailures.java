package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

/** Checks the cause of a failed application start. */
final class StartupFailures {

    private StartupFailures() {
    }

    /** Fails unless an {@link IllegalStateException} in the causes of the error has the message part. */
    static void expect(Throwable error, String messagePart) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof IllegalStateException && cause.getMessage() != null
                    && cause.getMessage().contains(messagePart)) {
                return;
            }
        }
        fail("expected an IllegalStateException with \"" + messagePart + "\", got " + error);
    }
}
