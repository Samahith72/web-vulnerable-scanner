package com.samahith.scanner.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * Facts about this scanner instance, from {@code GET /api/meta}.
 *
 * @param retainedScans    scans currently kept in memory (history resets on restart)
 * @param maxRetainedScans how many scans are kept at most
 */
public record MetaDto(
        String version,
        Instant startedAt,
        long uptimeSeconds,
        int retainedScans,
        int maxRetainedScans,
        int maxPagesPerScan,
        RateLimitDto rateLimit,
        List<ProfileDto> profiles) {

    /** Scans one client may start per window. */
    public record RateLimitDto(int maxScans, long windowSeconds) {
    }

    /** A scan profile and whether it can be used yet. */
    public record ProfileDto(String name, boolean available) {
    }
}
