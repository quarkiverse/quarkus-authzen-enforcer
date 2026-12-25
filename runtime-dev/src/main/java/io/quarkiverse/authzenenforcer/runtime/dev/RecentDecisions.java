package io.quarkiverse.authzenenforcer.runtime.dev;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.concurrent.locks.ReentrantLock;

import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.event.EnforcementCompleted;
import io.github.authzenenforcer.core.spi.PepListener;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import io.smallrye.mutiny.operators.multi.processors.SerializedProcessor;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Keeps the last {@value #SIZE} requests that the enforcer of the extension handled, for the Dev UI, and streams each
 * new one. Only in dev mode.
 * <p>
 * An entry holds what the event of the enforcer holds: no subject, no resource and no PDP response. The reason of a
 * refused request names the route and the variable or claim, never a value of the request; a failure is reported by
 * its type and message, without its causes, which may hold messages of application code.
 */
@Singleton
public class RecentDecisions implements PepListener {

    /** How many requests are kept. */
    static final int SIZE = 50;

    private final ReentrantLock lock = new ReentrantLock();
    private final ArrayDeque<JsonObject> last = new ArrayDeque<>(SIZE);
    private final SerializedProcessor<JsonObject, JsonObject> stream = BroadcastProcessor.<JsonObject> create()
            .serialized();

    @Override
    public void onEnforcementCompleted(EnforcementCompleted event) {
        JsonObject entry = entry(event);
        lock.lock();
        try {
            if (last.size() == SIZE) {
                last.removeLast();
            }
            last.addFirst(entry);
        } finally {
            lock.unlock();
        }
        // Outside the lock: the subscribers are the open Dev UI pages
        stream.onNext(entry);
    }

    /**
     * Returns the kept requests.
     *
     * @return the requests, the newest first
     */
    public JsonArray get() {
        JsonArray entries = new JsonArray();
        lock.lock();
        try {
            for (Iterator<JsonObject> it = last.iterator(); it.hasNext();) {
                entries.add(it.next());
            }
        } finally {
            lock.unlock();
        }
        return entries;
    }

    /** Forgets the kept requests. */
    public void clear() {
        lock.lock();
        try {
            last.clear();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the requests from now on.
     *
     * @return a stream of the requests, as they are handled
     */
    public Multi<JsonObject> stream() {
        return Multi.createFrom().publisher(stream);
    }

    private static JsonObject entry(EnforcementCompleted event) {
        JsonObject entry = new JsonObject()
                .put("time", event.getTime().toString())
                .put("kind", event.getKind().name())
                .put("method", event.getMethod())
                .put("route", event.getRoutePattern())
                .put("outcome", event.getOutcome().map(Enum::name).orElse("CANCELLED"))
                .put("durationMillis", event.getDuration().toNanos() / 1_000_000.0);
        event.getReason().ifPresent(reason -> entry.put("reason", reason));
        event.getFailure().ifPresent(failure -> entry.put("failure", failure.getMessage() == null
                ? failure.getClass().getName()
                : failure.getClass().getName() + ": " + failure.getMessage()));
        return entry;
    }
}
