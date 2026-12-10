package com.samahith.scanner.scan;

import java.util.Locale;
import java.util.Optional;

/** How thorough a scan is. Only QUICK exists until the scan engine upgrade. */
public enum ScanProfile {
    /** The current checks: headers, crawl, XSS, CSRF, JS libraries. */
    QUICK(true),
    /** Deeper checks with evidence; not implemented yet. */
    FULL(false);

    private final boolean available;

    ScanProfile(boolean available) {
        this.available = available;
    }

    public boolean available() {
        return available;
    }

    /** Parses a profile name case-insensitively; blank means QUICK. Empty for unknown names. */
    public static Optional<ScanProfile> parse(String name) {
        if (name == null || name.isBlank()) {
            return Optional.of(QUICK);
        }
        try {
            return Optional.of(valueOf(name.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
