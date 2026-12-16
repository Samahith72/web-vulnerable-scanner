package com.samahith.scanner.scan;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.check.Finding;

/**
 * One scan's live state. The scan thread updates it while the API reads consistent
 * {@link #snapshot() snapshots}, so every method is synchronized.
 *
 * <p>Findings keep the order they were found in; a finding's position in that list is its
 * stable id, used by the API and UI to link to it.
 */
public final class ScanRun {

    private final UUID id;
    private final String targetName;
    private final String targetUrl;
    private final boolean demo;
    private final ScanProfile profile;
    private final List<ScanPhase> plannedPhases;
    private final Clock clock;
    private final Instant queuedAt;

    private ScanStatus status = ScanStatus.QUEUED;
    private ScanPhase phase;
    private Instant startedAt;
    private Instant finishedAt;
    private String error;
    private int formsFound;
    private final List<String> pagesVisited = new ArrayList<>();
    private final List<Finding> findings = new ArrayList<>();

    public ScanRun(UUID id, String targetName, String targetUrl, boolean demo, ScanProfile profile,
                   List<ScanPhase> plannedPhases, Clock clock) {
        this.id = id;
        this.targetName = targetName;
        this.targetUrl = targetUrl;
        this.demo = demo;
        this.profile = profile;
        this.plannedPhases = List.copyOf(plannedPhases);
        this.clock = clock;
        this.queuedAt = clock.instant();
    }

    public UUID id() {
        return id;
    }

    public synchronized void markRunning() {
        status = ScanStatus.RUNNING;
        startedAt = clock.instant();
    }

    public synchronized void enterPhase(ScanPhase next) {
        phase = next;
    }

    public synchronized void pageVisited(String url) {
        pagesVisited.add(url);
    }

    public synchronized void addFindings(List<Finding> found) {
        findings.addAll(found);
    }

    public synchronized void formsFound(int count) {
        formsFound = count;
    }

    /** Ends the scan with COMPLETED or TIMED_OUT. */
    public synchronized void finish(ScanStatus outcome) {
        if (!outcome.isFinished()) {
            throw new IllegalArgumentException("Not a final status: " + outcome);
        }
        status = outcome;
        finishedAt = clock.instant();
        if (startedAt == null) {
            startedAt = finishedAt;
        }
    }

    /** Ends the scan as FAILED with a message safe to show to users. */
    public synchronized void fail(String message) {
        error = message;
        finish(ScanStatus.FAILED);
    }

    public synchronized ScanSnapshot snapshot() {
        return new ScanSnapshot(id, targetName, targetUrl, demo, profile, plannedPhases, status, phase, queuedAt,
                startedAt, finishedAt, error, formsFound, List.copyOf(pagesVisited), List.copyOf(findings), clock.instant());
    }
}
