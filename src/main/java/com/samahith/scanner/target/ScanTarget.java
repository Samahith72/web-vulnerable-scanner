package com.samahith.scanner.target;

import java.net.URI;
import java.util.List;

/**
 * A configured target, resolved to a concrete start URL.
 *
 * @param name         target name from configuration
 * @param baseUri      start URL of the scan
 * @param auth         login method
 * @param demo         true for the built-in demo site (the only target allowed on loopback)
 * @param username     login user, if any
 * @param password     login password, if any
 * @param excludePaths path substrings never to request
 */
public record ScanTarget(
        String name,
        URI baseUri,
        AuthType auth,
        boolean demo,
        String username,
        String password,
        List<String> excludePaths) {

    public ScanTarget {
        excludePaths = List.copyOf(excludePaths);
    }

    /** A target without login or exclusions, mostly for tests. */
    public static ScanTarget simple(String name, URI baseUri) {
        return new ScanTarget(name, baseUri, AuthType.NONE, false, null, null, List.of());
    }

    @Override
    public String toString() {
        // Never print the password.
        return "ScanTarget[name=" + name + ", baseUri=" + baseUri + ", auth=" + auth + ", demo=" + demo + "]";
    }
}
