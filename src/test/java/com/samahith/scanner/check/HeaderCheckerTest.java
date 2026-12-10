package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpHeaders;
import java.util.List;
import java.util.Map;

import com.samahith.scanner.TestHttp;
import com.samahith.scanner.http.ScanHttpClient;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.Test;

/** Port of tests/test_header_check.py, plus the HSTS-only-on-https fix. */
class HeaderCheckerTest {

    @StartStop
    final MockWebServer server = new MockWebServer();

    private final HeaderChecker checker = new HeaderChecker();

    @Test
    void allHeadersPresent() {
        server.enqueue(new MockResponse.Builder()
                .addHeader("Content-Security-Policy", "default-src 'self'")
                .addHeader("X-Frame-Options", "DENY")
                .addHeader("Strict-Transport-Security", "max-age=63072000")
                .addHeader("X-Content-Type-Options", "nosniff")
                .addHeader("Referrer-Policy", "no-referrer")
                .build());

        List<Finding> findings;
        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            findings = checker.check(http, server.url("/").uri());
        }

        assertThat(findings).isEmpty();
    }

    @Test
    void missingHeadersDetected() {
        server.enqueue(new MockResponse.Builder().build());

        List<Finding> findings;
        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            findings = checker.check(http, server.url("/").uri());
        }

        // The mock server is plain http, where HSTS does not apply, so 4 of the 5 headers are reported.
        assertThat(findings).hasSize(4);
        assertThat(findings).extracting(Finding::check)
                .contains("Missing Header: Content-Security-Policy")
                .doesNotContain("Missing Header: Strict-Transport-Security");
        assertThat(findings).allSatisfy(f -> assertThat(f.severity()).isEqualTo(Severity.MEDIUM));
    }

    @Test
    void connectionErrorHandled() {
        URI unreachable = server.url("/").uri();
        server.close();

        List<Finding> findings;
        try (ScanHttpClient http = TestHttp.clientFor(unreachable)) {
            findings = checker.check(http, unreachable);
        }

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).severity()).isEqualTo(Severity.ERROR);
    }

    @Test
    void hstsIsFlaggedOnlyForHttps() {
        HttpHeaders none = HttpHeaders.of(Map.of(), (a, b) -> true);

        assertThat(HeaderChecker.evaluate(URI.create("https://example.com/"), none))
                .hasSize(5)
                .extracting(Finding::check).contains("Missing Header: Strict-Transport-Security");
        assertThat(HeaderChecker.evaluate(URI.create("http://example.com/"), none))
                .hasSize(4)
                .extracting(Finding::check).doesNotContain("Missing Header: Strict-Transport-Security");
    }

    @Test
    void headerNamesAreCaseInsensitive() {
        HttpHeaders lower = HttpHeaders.of(Map.of(
                "content-security-policy", List.of("default-src 'self'"),
                "x-frame-options", List.of("DENY"),
                "x-content-type-options", List.of("nosniff"),
                "referrer-policy", List.of("no-referrer")), (a, b) -> true);

        assertThat(HeaderChecker.evaluate(URI.create("http://example.com/"), lower)).isEmpty();
    }
}
