package com.samahith.scanner.scan;

/** Lifecycle of a scan. */
public enum ScanStatus {
    /** Accepted, waiting for a free scan slot. */
    QUEUED,
    /** Checks are running. */
    RUNNING,
    /** All checks ran. */
    COMPLETED,
    /** The scan could not run (blocked target, unexpected error). */
    FAILED,
    /** The scan hit its time budget; results are partial. */
    TIMED_OUT;

    public boolean isFinished() {
        return this == COMPLETED || this == FAILED || this == TIMED_OUT;
    }
}
