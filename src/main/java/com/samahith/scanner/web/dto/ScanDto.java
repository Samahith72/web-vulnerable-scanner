package com.samahith.scanner.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full state of one scan, from {@code GET /api/scans/{id}}.
 *
 * @param plannedPhases  the phases this scan goes through, in order (LOGIN only for targets with auth)
 * @param status         QUEUED, RUNNING, COMPLETED, FAILED or TIMED_OUT
 * @param durationMillis run time so far or in total; null while queued
 * @param error          why a FAILED scan failed
 * @param findings       sorted by severity once the scan has finished; null while it runs
 *                       (use {@code /api/scans/{id}/findings} for live results)
 */
public record ScanDto(
        UUID id,
        String targetName,
        String profile,
        List<String> plannedPhases,
        String status,
        ProgressDto progress,
        Instant queuedAt,
        Instant startedAt,
        Instant finishedAt,
        Long durationMillis,
        int formsFound,
        List<String> pagesCrawled,
        SeverityCountsDto severityCounts,
        List<OwaspCountDto> owaspCounts,
        String error,
        List<FindingDto> findings) {
}
