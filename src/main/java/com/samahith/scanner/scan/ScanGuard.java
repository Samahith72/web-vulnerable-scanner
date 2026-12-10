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
 * Admission control for scans:
 * <ul>
 *   <li>a per-client sliding-window rate limit;</li>
 *   <li>a cap on accepted, unfinished scans (running plus queued), beyond which the scanner is busy;</li>
 *   <li>a cap on scans running at the same time; the rest wait in QUEUED.</li>
 * </ul>
 */
@Component
public class ScanGuard {

    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final int maxScans;
    private final Duration window;
    private final Semaphore inFlight;
    private final Semaphore running;
    private final Clock clock;
    private final Map<String, Deque<Instant>> history = new ConcurrentHashMap<>();

    @Autowired
    public ScanGuard(ScannerProperties properties) {
        this(properties.rateLimit().maxScans(), properties.rateLimit().window(), properties.maxConcurrentScans(),
                properties.maxQueuedScans(), Clock.systemUTC());
    }

    public ScanGuard(int maxScans, Duration window, int maxConcurrent, int maxQueued, Clock clock) {
        this.maxScans = maxScans;
        this.window = window;
        this.inFlight = new Semaphore(maxConcurrent + maxQueued);
        this.running = new Semaphore(maxConcurrent);
        this.clock = clock;
    }

    /** A slot held from acceptance until the scan finishes, or while it runs. */
    public interface Permit extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Accepts one scan for {@code clientId} or throws. Only accepted scans count against the
     * rate limit. Close the permit when the scan finishes.
     *
     * @throws ScanExceptions.RateLimitedException if the client is over its limit
     * @throws ScanExceptions.ScannerBusyException if too many scans are running or queued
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
            if (!inFlight.tryAcquire()) {
                throw new ScanExceptions.ScannerBusyException();
            }
            times.addLast(now);
        }
        if (history.size() > MAX_TRACKED_CLIENTS) {
            evictIdle(now);
        }
        return inFlight::release;
    }

    /** Waits for a running slot; the scan stays QUEUED until this returns. */
    public Permit awaitRunSlot() throws InterruptedException {
        running.acquire();
        return running::release;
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
