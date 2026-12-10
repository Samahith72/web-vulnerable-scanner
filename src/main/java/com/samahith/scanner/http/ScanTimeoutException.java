package com.samahith.scanner.http;

import java.io.IOException;

/** The scan used up its time budget; no further requests are sent. */
public class ScanTimeoutException extends IOException {

    public ScanTimeoutException() {
        super("Scan time budget exceeded");
    }
}
