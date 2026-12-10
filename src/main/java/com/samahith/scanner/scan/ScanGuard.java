package com.samahith.scanner.scan;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

import com.samahith.scanner.config.ScannerProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Admission control for scans: a per-client sliding-window rate limit and a global cap on
 * concurrent scans.
 */
@Component
public class ScanGuard {

    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final int maxScans;
    private final Duration window;
    private final Semaphore slots;
    private final Clock clock;
    private final Map<String, Deque<Instant>> history = new ConcurrentHashMap<>();

    @Autowired
    public ScanGuard(ScannerProperties properties) {
        this(properties.rateLimit().maxScans(), properties.rateLimit().window(), properties.maxConcurrentScans(),
                Clock.systemUTC());
    }

    public ScanGuard(int maxScans, Duration window, int maxConcurrent, Clock clock) {
        this.maxScans = maxScans;
        this.window = window;
        this.slots = new Semaphore(maxConcurrent);
        this.clock = clock;
    }

    /** A running scan's slot; close it when the scan ends. */
    public interface Permit extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Admits one scan for {@code clientId} or throws. Only admitted scans count against the
     * rate limit.
     */
    public Permit admit(String clientId) {
        Instant now = clock.instant();
        Deque<Instant> times = history.computeIfAbsent(clientId, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now);
            if (times.size() >= maxScans) {
                long retry = Math.max(1, Duration.between(now, times.peekFirst().plus(window)).toSeconds());
                throw new ScanExceptions.RateLimitedException(retry);
            }
            if (!slots.tryAcquire()) {
                throw new ScanExceptions.ScannerBusyException();
            }
            times.addLast(now);
        }
        if (history.size() > MAX_TRACKED_CLIENTS) {
            evictIdle(now);
        }
        return slots::release;
    }

    private void prune(Deque<Instant> times, Instant now) {
        Instant cutoff = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
            times.pollFirst();
        }
    }

    private void evictIdle(Instant now) {
        history.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), now);
                return e.getValue().isEmpty();
            }
        });
    }
}
