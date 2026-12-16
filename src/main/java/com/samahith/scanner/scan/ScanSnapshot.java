package com.samahith.scanner.scan;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.ScannerApplication;
import com.samahith.scanner.check.Finding;

/**
 * An immutable, consistent view of a {@link ScanRun} at one moment.
 *
 * @param demo     whether the target is the built-in demo site
 * @param plannedPhases the phases this scan will go through, in order
 * @param findings in discovery order; the index of a finding is its id
 * @param takenAt  when the snapshot was taken, for elapsed-time display of running scans
 */
public record ScanSnapshot(
        UUID id,
        String targetName,
        String targetUrl,
        boolean demo,
        ScanProfile profile,
        List<ScanPhase> plannedPhases,
        ScanStatus status,
        ScanPhase phase,
        Instant queuedAt,
        Instant startedAt,
        Instant finishedAt,
        String error,
        int formsFound,
        List<String> pagesVisited,
        List<Finding> findings,
        Instant takenAt) {

    /** Run time so far (running) or in total (finished); null while queued. */
    public Long durationMillis() {
        if (startedAt == null) {
            return null;
        }
        Instant end = finishedAt != null ? finishedAt : takenAt;
        return Duration.between(startedAt, end).toMillis();
    }

    /** The finished scan as the HTML report renders it. */
    /** {@code url} as the UI and report show it; see {@link DisplayUrl}. */
    public String displayUrl(String url) {
        return DisplayUrl.of(url, targetUrl, demo);
    }

    public ScanReport toReport() {
        Instant start = startedAt != null ? startedAt : queuedAt;
        Instant end = finishedAt != null ? finishedAt : takenAt;
        return ScanReport.of(id, targetName, targetUrl, demo, start, end, pagesVisited, formsFound, findings,
                ScannerApplication.VERSION);
    }
}
