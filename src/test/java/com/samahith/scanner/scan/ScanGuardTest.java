package com.samahith.scanner.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class ScanGuardTest {

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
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
            return this;
        }
    }

    @Test
    void rateLimitsPerClientAndRecovers() {
        MutableClock clock = new MutableClock();
        ScanGuard guard = new ScanGuard(2, Duration.ofMinutes(10), 5, 0, clock);

        guard.admit("1.2.3.4").close();
        guard.admit("1.2.3.4").close();
        assertThatThrownBy(() -> guard.admit("1.2.3.4"))
                .isInstanceOfSatisfying(ScanExceptions.RateLimitedException.class,
                        e -> assertThat(e.retryAfterSeconds()).isEqualTo(600));

        guard.admit("5.6.7.8").close(); // other clients are unaffected

        clock.advance(Duration.ofMinutes(10).plusSeconds(1));
        guard.admit("1.2.3.4").close();
    }

    @Test
    void limitsConcurrentScans() {
        ScanGuard guard = new ScanGuard(100, Duration.ofMinutes(10), 1, 0, new MutableClock());

        ScanGuard.Permit running = guard.admit("a");
        assertThatThrownBy(() -> guard.admit("b")).isInstanceOf(ScanExceptions.ScannerBusyException.class);

        running.close();
        guard.admit("b").close();
    }

    @Test
    void refusedScansDoNotCountAgainstTheRateLimit() {
        ScanGuard guard = new ScanGuard(1, Duration.ofMinutes(10), 1, 0, new MutableClock());

        ScanGuard.Permit running = guard.admit("a");
        assertThatThrownBy(() -> guard.admit("b")).isInstanceOf(ScanExceptions.ScannerBusyException.class);
        running.close();

        guard.admit("b").close();
    }

    @Test
    void queuedScansAreAcceptedUpToTheQueueLimit() throws Exception {
        ScanGuard guard = new ScanGuard(100, Duration.ofMinutes(10), 1, 2, new MutableClock());

        ScanGuard.Permit a = guard.admit("a");
        guard.admit("b");
        guard.admit("c");
        assertThatThrownBy(() -> guard.admit("d")).isInstanceOf(ScanExceptions.ScannerBusyException.class);

        // Only one may run at a time; the others wait.
        ScanGuard.Permit slot = guard.awaitRunSlot();
        Thread waiter = Thread.startVirtualThread(() -> {
            try (ScanGuard.Permit next = guard.awaitRunSlot()) {
                // acquired after the first slot is released
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread.sleep(50);
        assertThat(waiter.isAlive()).isTrue();
        slot.close();
        waiter.join(2000);
        assertThat(waiter.isAlive()).isFalse();

        a.close();
        guard.admit("d").close();
    }

    @Test
    void storeKeepsOnlyTheMostRecentScans() {
        ScanStore store = new ScanStore(2);
        ScanRun a = ScanRunFixtures.queued("a");
        ScanRun b = ScanRunFixtures.queued("b");
        ScanRun c = ScanRunFixtures.queued("c");

        store.save(a);
        store.save(b);
        store.save(c);

        assertThat(store.find(a.id())).isEmpty();
        assertThat(store.recent()).extracting(r -> r.snapshot().targetName()).containsExactly("c", "b");
        assertThat(store.size()).isEqualTo(2);
    }
}
