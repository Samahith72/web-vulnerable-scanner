package com.samahith.scanner.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/scans}. Any other property, such as a URL, is ignored: scans are
 * requested by target name only.
 *
 * @param targetName name of a configured target
 * @param profile    QUICK (default) or FULL; FULL is not available yet
 */
public record CreateScanRequest(@NotBlank @Size(max = 64) String targetName, @Size(max = 16) String profile) {
}
