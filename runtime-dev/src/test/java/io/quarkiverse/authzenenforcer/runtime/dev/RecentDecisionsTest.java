package io.quarkiverse.authzenenforcer.runtime.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import io.github.authzenenforcer.core.enforce.EnforcementResult;
import io.github.authzenenforcer.core.event.EnforcementCompleted;
import io.smallrye.mutiny.subscription.Cancellable;
import io.vertx.core.json.JsonObject;

class RecentDecisionsTest {

    @Test
    void keepsTheLastRequestsNewestFirst() {
        RecentDecisions decisions = new RecentDecisions();

        for (int i = 0; i < RecentDecisions.SIZE + 5; i++) {
            decisions.onEnforcementCompleted(route("/documents/" + i));
        }

        assertEquals(RecentDecisions.SIZE, decisions.get().size());
        assertEquals("/documents/" + (RecentDecisions.SIZE + 4), decisions.get().getJsonObject(0).getString("route"));
        assertEquals("/documents/5", decisions.get().getJsonObject(RecentDecisions.SIZE - 1).getString("route"));

        decisions.clear();

        assertEquals(0, decisions.get().size());
    }

    @Test
    void streamsEachRequestToEverySubscriber() {
        RecentDecisions decisions = new RecentDecisions();
        decisions.onEnforcementCompleted(route("/before"));
        List<JsonObject> first = new CopyOnWriteArrayList<>();
        List<JsonObject> second = new CopyOnWriteArrayList<>();
        Cancellable one = decisions.stream().subscribe().with(first::add);
        Cancellable two = decisions.stream().subscribe().with(second::add);

        decisions.onEnforcementCompleted(route("/documents/{id}"));
        one.cancel();
        decisions.onEnforcementCompleted(route("/after"));
        two.cancel();

        // Only what comes after the subscription, until it is cancelled
        assertEquals(List.of("/documents/{id}"), first.stream().map(entry -> entry.getString("route")).toList());
        assertEquals(List.of("/documents/{id}", "/after"),
                second.stream().map(entry -> entry.getString("route")).toList());
    }

    @Test
    void reportsAFailureByItsTypeAndMessageOnly() {
        RecentDecisions decisions = new RecentDecisions();

        decisions.onEnforcementCompleted(EnforcementCompleted.builder()
                .kind(EnforcementCompleted.Kind.PERMISSION)
                .outcome(EnforcementResult.Outcome.FAILED)
                .failure(new IllegalStateException("no decision", new RuntimeException("cause detail")))
                .duration(Duration.ofMillis(3))
                .time(Instant.parse("2026-12-25T10:00:00Z"))
                .build());

        JsonObject entry = decisions.get().getJsonObject(0);
        assertEquals("PERMISSION", entry.getString("kind"));
        assertEquals("FAILED", entry.getString("outcome"));
        assertEquals("", entry.getString("route"));
        assertEquals("java.lang.IllegalStateException: no decision", entry.getString("failure"));
        assertEquals(3.0, entry.getDouble("durationMillis"));
        assertEquals("2026-12-25T10:00:00Z", entry.getString("time"));
        assertFalse(entry.encode().contains("cause detail"));
    }

    private static EnforcementCompleted route(String routePattern) {
        return EnforcementCompleted.builder()
                .kind(EnforcementCompleted.Kind.ROUTE)
                .method("GET")
                .routePattern(routePattern)
                .outcome(EnforcementResult.Outcome.PERMITTED)
                .duration(Duration.ofMillis(1))
                .time(Instant.now())
                .build();
    }
}
