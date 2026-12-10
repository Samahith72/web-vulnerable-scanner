package com.samahith.scanner.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One row of {@code GET /api/scans}. */
public record ScanSummaryDto(
        UUID id,
        String targetName,
        String profile,
        String status,
        String phase,
        Instant queuedAt,
        Instant startedAt,
        Instant finishedAt,
        Long durationMillis,
        int pagesVisited,
        int totalFindings,
        SeverityCountsDto severityCounts,
        List<OwaspCountDto> owaspCounts) {
}
