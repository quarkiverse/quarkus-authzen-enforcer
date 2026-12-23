package io.quarkiverse.authzenenforcer.runtime;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

import io.github.authzenenforcer.core.auth.AccessCredential;
import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.quarkus.oidc.client.OidcClient;
import io.quarkus.oidc.client.Tokens;
import io.smallrye.mutiny.Uni;

/**
 * Supplies the PEP's bearer token from a Quarkus {@link OidcClient}.
 *
 * <p>
 * The token is cached until shortly before it expires: by the client's {@code refresh-token-time-skew} when it is set,
 * otherwise by {@link #DEFAULT_REFRESH_SKEW}, but at most by half the token's lifetime, so that a short-lived token is
 * not requested again for every PDP request. Then a single caller starts a token request, with the refresh token when
 * there is a valid one, while the others wait for its result without blocking. A token request that takes longer than
 * the refresh timeout is cancelled and fails the callers that wait for it; the next call starts another one. When the
 * PDP rejects the token, or a refresh fails, the token is dropped, and the next call requests a new one without the
 * refresh token.
 */
final class OidcClientCredentials implements CredentialProvider {

    /** How long before it expires a token is replaced, unless the client's {@code refresh-token-time-skew} is set. */
    static final Duration DEFAULT_REFRESH_SKEW = Duration.ofSeconds(60);

    private static final String BEARER = "Bearer";

    private final OidcClient client;
    private final String description;
    private final Duration refreshTimeout;
    private final Clock clock;
    private final AtomicReference<Token> current = new AtomicReference<>();
    private final ReentrantLock lock = new ReentrantLock();
    private CompletableFuture<AccessCredential> refresh;

    /**
     * Creates the provider.
     *
     * @param client the client that obtains the tokens
     * @param description names the client in error messages
     * @param refreshTimeout how long callers wait for a token request before it is cancelled
     * @param clock the clock the expiry of a token is measured with
     */
    OidcClientCredentials(OidcClient client, String description, Duration refreshTimeout, Clock clock) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.description = Objects.requireNonNull(description, "description must not be null");
        this.refreshTimeout = Objects.requireNonNull(refreshTimeout, "refreshTimeout must not be null");
        if (refreshTimeout.isNegative() || refreshTimeout.isZero()) {
            throw new IllegalArgumentException("refreshTimeout must be positive");
        }
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public AccessCredential getCredential() {
        try {
            return getCredentialAsync().join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw e;
        }
    }

    @Override
    public CompletableFuture<AccessCredential> getCredentialAsync() {
        Token token = current.get();
        if (isUsable(token)) {
            return CompletableFuture.completedFuture(token.credential());
        }
        CompletableFuture<AccessCredential> pending;
        lock.lock();
        try {
            // Another caller may have obtained a token since
            token = current.get();
            if (isUsable(token)) {
                return CompletableFuture.completedFuture(token.credential());
            }
            if (refresh != null) {
                return refresh;
            }
            pending = new CompletableFuture<>();
            refresh = pending;
        } finally {
            lock.unlock();
        }
        // Started outside the lock, which only guards the pending refresh
        Token previous = token;
        try {
            request(previous)
                    // The token request of the client has a connect timeout but none for the response
                    .ifNoItem().after(refreshTimeout)
                    .failWith(() -> new IllegalStateException("The token request of " + description
                            + " did not complete within " + refreshTimeout))
                    .subscribe().with(tokens -> settle(pending, previous, tokens, null),
                            failure -> settle(pending, previous, null, failure));
        } catch (RuntimeException e) {
            // A client that throws instead of returning a failed Uni must not leave the waiting callers without a result
            settle(pending, previous, null, e);
        }
        return pending;
    }

    private Uni<Tokens> request(Token previous) {
        if (previous != null) {
            Tokens tokens = previous.tokens();
            if (tokens.getRefreshToken() != null && !tokens.isRefreshTokenExpired()) {
                return client.refreshTokens(tokens.getRefreshToken());
            }
        }
        return client.getTokens();
    }

    private void settle(CompletableFuture<AccessCredential> pending, Token previous, Tokens tokens, Throwable failure) {
        lock.lock();
        try {
            if (refresh == pending) {
                refresh = null;
            }
        } finally {
            lock.unlock();
        }
        if (failure == null) {
            try {
                pending.complete(accept(tokens));
                return;
            } catch (RuntimeException e) {
                failure = e;
            }
        }
        // A refresh token that no longer works must not be tried again
        if (previous != null) {
            current.compareAndSet(previous, null);
        }
        pending.completeExceptionally(failure instanceof RuntimeException
                ? failure
                : new IllegalStateException("Obtaining the PEP's token from " + description + " failed", failure));
    }

    private AccessCredential accept(Tokens tokens) {
        if (tokens == null || tokens.getAccessToken() == null) {
            throw new IllegalStateException("The token endpoint of " + description + " issued no access token");
        }
        String type = tokens.get("token_type");
        if (type != null && !BEARER.equalsIgnoreCase(type)) {
            throw new IllegalStateException("The token endpoint of " + description + " issued a " + type
                    + " token; only bearer tokens are supported");
        }
        AccessCredential credential;
        try {
            credential = AccessCredential.bearer(tokens.getAccessToken());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The token endpoint of " + description + " issued a token that is not a"
                    + " valid bearer token", e);
        }
        current.set(new Token(tokens, credential, clock.instant()));
        return credential;
    }

    @Override
    public void invalidate(AccessCredential rejected) {
        Token token = current.get();
        // Only the current token: a concurrent request may report one that was already replaced
        if (token != null && token.credential() == rejected) {
            current.compareAndSet(token, null);
        }
    }

    private boolean isUsable(Token token) {
        if (token == null) {
            return false;
        }
        Long expiresAt = token.tokens().getAccessTokenExpiresAt();
        if (expiresAt == null) {
            return true;
        }
        Instant expiry = Instant.ofEpochSecond(expiresAt);
        return clock.instant().isBefore(expiry.minus(skew(token, expiry)));
    }

    // The client's setting as it is; the default at most half the lifetime
    private static Duration skew(Token token, Instant expiry) {
        Long configured = token.tokens().getRefreshTokenTimeSkew();
        if (configured != null) {
            return Duration.ofSeconds(configured);
        }
        Duration halfLifetime = Duration.between(token.obtainedAt(), expiry).dividedBy(2);
        if (halfLifetime.isNegative()) {
            return Duration.ZERO;
        }
        return halfLifetime.compareTo(DEFAULT_REFRESH_SKEW) < 0 ? halfLifetime : DEFAULT_REFRESH_SKEW;
    }

    private record Token(Tokens tokens, AccessCredential credential, Instant obtainedAt) {
    }
}
