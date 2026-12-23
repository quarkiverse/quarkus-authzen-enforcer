package io.quarkiverse.authzenenforcer.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.quarkus.oidc.client.OidcClient;
import io.quarkus.oidc.client.Tokens;
import io.smallrye.mutiny.Uni;
import io.vertx.core.json.JsonObject;

class OidcClientCredentialsTest {

    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final MutableClock clock = new MutableClock(START);
    private final FakeOidcClient client = new FakeOidcClient();

    @Test
    void cachesTheTokenUntilShortlyBeforeItExpires() {
        client.answers(tokens("first", 300, null, null), tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(239));
        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(240));
        assertEquals("second", token(credentials));

        assertEquals(List.of("getTokens", "getTokens"), client.calls());
    }

    @Test
    void usesTheRefreshTokenTimeSkewOfTheClient() {
        client.answers(tokens("first", 300, Duration.ofSeconds(10), null), tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(289));
        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(290));
        assertEquals("second", token(credentials));
    }

    @Test
    void replacesAShortLivedTokenAfterHalfItsLifetime() {
        client.answers(tokens("first", 30, null, null), tokens("second", 30, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(14));
        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(15));
        assertEquals("second", token(credentials));
    }

    @Test
    void keepsATokenWithoutExpiry() {
        client.answers(tokens("first", null, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plus(Duration.ofDays(365)));
        assertEquals("first", token(credentials));
        assertEquals(1, client.calls().size());
    }

    @Test
    void refreshesWithTheRefreshToken() {
        client.answers(tokens("first", 300, null, "refresh-1"), tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(300));
        assertEquals("second", token(credentials));

        assertEquals(List.of("getTokens", "refreshTokens:refresh-1"), client.calls());
    }

    @Test
    void requestsNewTokensAfterAFailedRefresh() {
        client.answers(tokens("first", 300, null, "refresh-1"));
        client.fails(new IllegalStateException("refresh token revoked"));
        client.answers(tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("first", token(credentials));
        clock.set(START.plusSeconds(300));
        assertEquals("refresh token revoked", assertThrows(IllegalStateException.class, credentials::getCredential)
                .getMessage());
        assertEquals("second", token(credentials));

        assertEquals(List.of("getTokens", "refreshTokens:refresh-1", "getTokens"), client.calls());
    }

    @Test
    void sharesOneTokenRequestAmongConcurrentCallers() {
        CompletableFuture<Tokens> answer = new CompletableFuture<>();
        client.pending(answer);
        OidcClientCredentials credentials = credentials();

        CompletableFuture<AccessCredential> first = credentials.getCredentialAsync();
        CompletableFuture<AccessCredential> second = credentials.getCredentialAsync();
        assertSame(first, second);
        assertFalse(first.isDone());

        answer.complete(tokens("first", 300, null, null));
        assertEquals("first", ((AccessCredential.Bearer) first.join()).getToken());
        assertEquals(1, client.calls().size());
    }

    @Test
    void cancelsATokenRequestThatTakesLongerThanTheRefreshTimeout() {
        AtomicBoolean cancelled = new AtomicBoolean();
        client.hangs(cancelled);
        client.answers(tokens("second", 300, null, null));
        OidcClientCredentials credentials = new OidcClientCredentials(client, "the default OIDC client",
                Duration.ofMillis(100), clock);

        CompletionException failure = assertThrows(CompletionException.class,
                () -> credentials.getCredentialAsync().orTimeout(5, TimeUnit.SECONDS).join());
        assertEquals("The token request of the default OIDC client did not complete within PT0.1S",
                failure.getCause().getMessage());
        assertTrue(cancelled.get());
        assertEquals("second", token(credentials));
    }

    @Test
    void requestsANewTokenAfterThePdpRejectedTheCurrentOne() {
        client.answers(tokens("first", 300, null, "refresh-1"), tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        AccessCredential rejected = credentials.getCredential();
        credentials.invalidate(rejected);
        assertEquals("second", token(credentials));
        // The refresh token came with the rejected token, so it is not used
        assertEquals(List.of("getTokens", "getTokens"), client.calls());
    }

    @Test
    void ignoresTheRejectionOfATokenThatWasAlreadyReplaced() {
        client.answers(tokens("first", 300, null, null), tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();

        AccessCredential rejected = credentials.getCredential();
        credentials.invalidate(rejected);
        AccessCredential replacement = credentials.getCredential();
        credentials.invalidate(rejected);

        assertSame(replacement, credentials.getCredential());
        assertEquals(2, client.calls().size());
    }

    @Test
    void refusesATokenThatIsNotABearerToken() {
        client.answers(tokens("first", 300, null, null, "DPoP"));
        OidcClientCredentials credentials = credentials();

        assertEquals("The token endpoint of the default OIDC client issued a DPoP token; only bearer tokens are"
                + " supported", assertThrows(IllegalStateException.class, credentials::getCredential).getMessage());
    }

    @Test
    void refusesATokenThatIsNotAValidBearerToken() {
        client.answers(tokens("not a token", 300, null, null));
        OidcClientCredentials credentials = credentials();

        assertEquals("The token endpoint of the default OIDC client issued a token that is not a valid bearer token",
                assertThrows(IllegalStateException.class, credentials::getCredential).getMessage());
    }

    @Test
    void failsTheCallersWhenTheClientThrows() {
        client.fails(new IllegalStateException("client closed"));
        client.answers(tokens("second", 300, null, null));
        OidcClientCredentials credentials = credentials();
        client.throwsOnNextCall(new IllegalStateException("client closed"));

        assertEquals("client closed", assertThrows(IllegalStateException.class, credentials::getCredential)
                .getMessage());
        // A failed attempt does not leave a pending refresh behind
        assertEquals("client closed", assertThrows(IllegalStateException.class, credentials::getCredential)
                .getMessage());
        assertEquals("second", token(credentials));
    }

    private OidcClientCredentials credentials() {
        return new OidcClientCredentials(client, "the default OIDC client", TIMEOUT, clock);
    }

    private static String token(OidcClientCredentials credentials) {
        return ((AccessCredential.Bearer) credentials.getCredential()).getToken();
    }

    private Tokens tokens(String accessToken, Integer expiresIn, Duration skew, String refreshToken) {
        return tokens(accessToken, expiresIn, skew, refreshToken, "Bearer");
    }

    private Tokens tokens(String accessToken, Integer expiresIn, Duration skew, String refreshToken, String type) {
        Long expiresAt = expiresIn == null ? null : clock.instant().getEpochSecond() + expiresIn;
        JsonObject response = new JsonObject(Map.of("access_token", accessToken, "token_type", type));
        return new Tokens(accessToken, expiresAt, skew, refreshToken, null, response, "pep");
    }

    /** Answers the token requests in order, with tokens, failures or pending results. */
    private static final class FakeOidcClient implements OidcClient {

        private final List<Uni<Tokens>> answers = new ArrayList<>();
        private final List<String> calls = new ArrayList<>();
        private RuntimeException thrown;

        void answers(Tokens... tokens) {
            for (Tokens t : tokens) {
                answers.add(Uni.createFrom().item(t));
            }
        }

        void fails(RuntimeException failure) {
            answers.add(Uni.createFrom().failure(failure));
        }

        void pending(CompletableFuture<Tokens> answer) {
            answers.add(Uni.createFrom().completionStage(answer));
        }

        void hangs(AtomicBoolean cancelled) {
            answers.add(Uni.createFrom().<Tokens> nothing().onCancellation().invoke(() -> cancelled.set(true)));
        }

        void throwsOnNextCall(RuntimeException exception) {
            thrown = exception;
        }

        List<String> calls() {
            return calls;
        }

        @Override
        public Uni<Tokens> getTokens(Map<String, String> additionalGrantParameters) {
            return next("getTokens");
        }

        @Override
        public Uni<Tokens> refreshTokens(String refreshToken, Map<String, String> additionalGrantParameters) {
            return next("refreshTokens:" + refreshToken);
        }

        @Override
        public Uni<Boolean> revokeAccessToken(String accessToken, Map<String, String> additionalParameters) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close() {
        }

        private Uni<Tokens> next(String call) {
            if (thrown != null) {
                RuntimeException exception = thrown;
                thrown = null;
                throw exception;
            }
            calls.add(call);
            return answers.remove(0);
        }
    }

    private static final class MutableClock extends Clock {

        private volatile Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            now = instant;
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
