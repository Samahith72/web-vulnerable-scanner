package com.samahith.scanner.scan;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.check.Finding;

/** Builds reports for tests. */
public final class ScanReportFixtures {

    private ScanReportFixtures() {
    }

    public static ScanReport withFindings(String target, List<Finding> findings) {
        Instant t = Instant.parse("2026-01-01T12:00:00Z");
        return ScanReport.of(UUID.randomUUID(), target, "http://test.com", t, t.plusMillis(1500),
                List.of("http://test.com/"), 0, findings, "2.0.0");
    }

    public static ScanReport empty(String target) {
        return withFindings(target, List.of());
    }
}
