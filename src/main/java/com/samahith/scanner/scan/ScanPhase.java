package com.samahith.scanner.scan;

/** The step a running scan is in, in execution order. LOGIN only runs for targets with auth. */
public enum ScanPhase {
    LOGIN,
    HEADERS,
    CRAWL,
    XSS,
    CSRF,
    JS;

    /** The phases a scan of a target runs, in order: LOGIN only when the target needs a login. */
    public static java.util.List<ScanPhase> planFor(boolean login) {
        return java.util.Arrays.stream(values()).filter(p -> login || p != LOGIN).toList();
    }
}
