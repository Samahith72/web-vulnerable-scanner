package com.samahith.scanner.scan;

/** Reasons a scan request is refused. */
public final class ScanExceptions {

    private ScanExceptions() {
    }

    /** The requested target is not on the allow-list. */
    public static class UnknownTargetException extends RuntimeException {
        public UnknownTargetException() {
            super("Unknown target. Choose one of the configured targets.");
        }
    }

    /** The client started too many scans recently. */
    public static class RateLimitedException extends RuntimeException {
        private final long retryAfterSeconds;

        public RateLimitedException(long retryAfterSeconds) {
            super("Too many scans from this address. Try again in " + retryAfterSeconds + " seconds.");
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public long retryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    /** All scan slots are in use. */
    public static class ScannerBusyException extends RuntimeException {
        public ScannerBusyException() {
            super("The scanner is busy with other scans. Try again shortly.");
        }
    }

    /** No scan with that id is (still) in memory. */
    public static class ScanNotFoundException extends RuntimeException {
        public ScanNotFoundException() {
            super("Scan not found. Only the most recent scans are kept.");
        }
    }

    /** The requested profile does not exist or is not available yet. */
    public static class ProfileUnavailableException extends RuntimeException {
        public ProfileUnavailableException(String message) {
            super(message);
        }
    }

    /** The scan has not finished yet, so it has no report. */
    public static class ScanNotFinishedException extends RuntimeException {
        public ScanNotFinishedException() {
            super("The scan has not finished yet.");
        }
    }

    /** No finding with that id in the scan. */
    public static class FindingNotFoundException extends RuntimeException {
        public FindingNotFoundException() {
            super("Finding not found.");
        }
    }

    /** A query parameter is out of range. */
    public static class InvalidParameterException extends RuntimeException {
        public InvalidParameterException(String message) {
            super(message);
        }
    }
}
