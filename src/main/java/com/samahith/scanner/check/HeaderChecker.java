package com.samahith.scanner.check;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpHeaders;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.samahith.scanner.http.HttpResult;
import com.samahith.scanner.http.ScanHttpClient;

/**
 * Checks the target's response for missing HTTP security headers.
 * Maps to OWASP A05:2021 Security Misconfiguration.
 */
public class HeaderChecker {

    public static final String HSTS = "Strict-Transport-Security";

    /** Headers checked, with what each one protects against. */
    public static final Map<String, String> SECURITY_HEADERS;

    static {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Security-Policy",
                "Helps prevent XSS by restricting where scripts and styles can load from.");
        headers.put("X-Frame-Options",
                "Prevents clickjacking by controlling whether the page can be embedded in a frame.");
        headers.put(HSTS,
                "Forces browsers to use HTTPS, preventing downgrade attacks.");
        headers.put("X-Content-Type-Options",
                "Prevents MIME-sniffing attacks by enforcing declared content types.");
        headers.put("Referrer-Policy",
                "Controls how much referrer information is leaked to other sites.");
        SECURITY_HEADERS = java.util.Collections.unmodifiableMap(headers);
    }

    /** Fetches {@code url} and reports missing headers, or one Error finding if it cannot be fetched. */
    public List<Finding> check(ScanHttpClient http, URI url) {
        HttpResult response;
        try {
            response = http.get(url);
        } catch (IOException e) {
            return List.of(Finding.error("Header Check", url.toString(),
                    "Could not connect to " + url + ": " + e.getMessage(),
                    "Verify the target URL is correct and reachable."));
        }
        return evaluate(url, response.headers());
    }

    /**
     * Reports the security headers missing from {@code headers}. HSTS is only expected on
     * https: browsers ignore it over plain http, so flagging it there is noise.
     */
    public static List<Finding> evaluate(URI url, HttpHeaders headers) {
        boolean https = "https".equalsIgnoreCase(url.getScheme());
        List<Finding> findings = new ArrayList<>();
        SECURITY_HEADERS.forEach((header, explanation) -> {
            if (header.equals(HSTS) && !https) {
                return;
            }
            if (headers.firstValue(header).isEmpty()) {
                findings.add(new Finding("Missing Header: " + header, Severity.MEDIUM, Finding.A05,
                        url.toString(), explanation,
                        "Add the '" + header + "' header to server responses."));
            }
        });
        return findings;
    }
}
