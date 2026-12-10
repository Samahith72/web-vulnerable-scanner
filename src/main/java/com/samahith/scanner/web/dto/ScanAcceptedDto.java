package com.samahith.scanner.web.dto;

import java.util.UUID;

/** Response of {@code POST /api/scans}: the scan was accepted and will run in the background. */
public record ScanAcceptedDto(UUID id, String status) {
}
