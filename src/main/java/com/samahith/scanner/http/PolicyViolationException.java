package com.samahith.scanner.http;

import java.io.IOException;
import java.net.URI;

/** A URL the scan policy refuses to request. */
public class PolicyViolationException extends IOException {

    private final URI uri;

    public PolicyViolationException(URI uri, String reason) {
        super("Blocked " + uri + ": " + reason);
        this.uri = uri;
    }

    public URI uri() {
        return uri;
    }
}
