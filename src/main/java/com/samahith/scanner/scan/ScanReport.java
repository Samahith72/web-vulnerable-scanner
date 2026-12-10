package com.samahith.scanner.scan;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.Severity;

/**
 * The result of one scan, as returned by the API and rendered in the HTML report.
 *
 * @param findings sorted High, Medium, Low, Error
 * @param summary  number of findings per severity, in severity order
 */
public record ScanReport(
        UUID id,
        String targetName,
        String targetUrl,
        Instant startedAt,
        Instant finishedAt,
        long durationMillis,
        List<String> pagesCrawled,
        int formsFound,
        Map<String, Integer> summary,
        List<Finding> findings,
        String scannerVersion) {

    public ScanReport {
        pagesCrawled = List.copyOf(pagesCrawled);
        findings = List.copyOf(findings);
        summary = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(summary));
    }

    /** Builds a report, sorting the findings and counting them per severity. */
    public static ScanReport of(UUID id, String targetName, String targetUrl, Instant startedAt, Instant finishedAt,
                                List<String> pagesCrawled, int formsFound, List<Finding> findings, String version) {
        List<Finding> sorted = findings.stream().sorted(Finding.BY_SEVERITY).toList();
        return new ScanReport(id, targetName, targetUrl, startedAt, finishedAt,
                Duration.between(startedAt, finishedAt).toMillis(), pagesCrawled, formsFound,
                countBySeverity(sorted), sorted, version);
    }

    /** Counts per severity label, every severity present (zero when none). */
    public static Map<String, Integer> countBySeverity(List<Finding> findings) {
        Map<Severity, Integer> counts = new EnumMap<>(Severity.class);
        for (Severity s : Severity.values()) {
            counts.put(s, 0);
        }
        findings.forEach(f -> counts.merge(f.severity(), 1, Integer::sum));
        Map<String, Integer> byLabel = new LinkedHashMap<>();
        counts.forEach((s, n) -> byLabel.put(s.label(), n));
        return byLabel;
    }

    /** Short listing entry. */
    public record Summary(UUID id, String targetName, Instant startedAt, int totalFindings, Map<String, Integer> summary) {
    }

    public Summary toSummary() {
        return new Summary(id, targetName, startedAt, findings.size(), summary);
    }
}
