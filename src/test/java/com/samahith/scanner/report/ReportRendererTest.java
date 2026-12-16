package com.samahith.scanner.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.Severity;
import com.samahith.scanner.scan.ScanReportFixtures;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Port of tests/test_report.py, plus the HTML-escaping fix. */
class ReportRendererTest {

    private static final ReportRenderer RENDERER = ReportRenderer.standalone();

    private static Finding finding(String check, Severity severity, String description) {
        return new Finding(check, severity, null, null, description, "r");
    }

    private static String render(List<Finding> findings) {
        return RENDERER.render(ScanReportFixtures.withFindings("demo", findings));
    }

    @Nested
    class SeverityBadge {

        @Test
        void highBadgeContainsSeverity() {
            assertThat(render(List.of(finding("c", Severity.HIGH, "d"))))
                    .contains("<span class=\"badge sev-high\">High</span>");
        }

        @Test
        void badgeIsHtml() {
            assertThat(render(List.of(finding("c", Severity.MEDIUM, "d"))))
                    .contains("<span class=\"badge sev-medium\">Medium</span>");
        }
    }

    @Nested
    class SummaryBar {

        @Test
        void countsSeveritiesCorrectly() {
            String html = render(List.of(
                    finding("a", Severity.HIGH, "d"),
                    finding("b", Severity.HIGH, "d"),
                    finding("c", Severity.MEDIUM, "d"),
                    finding("d", Severity.LOW, "d")));

            // Shows a count of 2 for High.
            assertThat(html).contains("<div class=\"count\">2</div>");
            assertThat(html).contains(">2<");
        }

        @Test
        void emptyFindingsShowsZeros() {
            assertThat(render(List.of())).contains(">0<");
        }
    }

    @Nested
    class GenerateHtmlReport {

        @Test
        void reportIsAnHtmlDocument() {
            assertThat(render(List.of())).startsWith("<!DOCTYPE html>").contains("</html>");
        }

        @Test
        void reportContainsTarget() {
            assertThat(render(List.of())).contains("http://test.com");
        }

        @Test
        void reportContainsFindings() {
            String html = render(List.of(new Finding("Missing Header: X-Frame-Options", Severity.MEDIUM, null, null,
                    "Clickjacking risk", "Add X-Frame-Options header")));

            assertThat(html).contains("X-Frame-Options").contains("Clickjacking risk");
        }

        @Test
        void reportSortedBySeverity() {
            String html = render(List.of(
                    finding("Low finding", Severity.LOW, "d"),
                    finding("High finding", Severity.HIGH, "d")));

            // High appears before Low in the document.
            assertThat(html.indexOf("High finding")).isLessThan(html.indexOf("Low finding"));
        }

        @Test
        void emptyFindingsShowsNoVulnerabilitiesMessage() {
            assertThat(render(List.of())).contains("No vulnerabilities found");
        }
    }

    @Test
    void demoUrlsAreShownRelativeToTheTarget() {
        var run = com.samahith.scanner.scan.ScanRunFixtures.completedDemo(List.of(new Finding("Reflected XSS",
                Severity.HIGH, Finding.A03, "http://127.0.0.1:8080/demo/search?q=x", "reflected", "Escape output")));
        run.pageVisited("http://127.0.0.1:8080/demo/contact");

        String html = RENDERER.render(run.snapshot().toReport());

        assertThat(html).contains("<code>/demo/search?q=x</code>")
                .contains("<code>/demo/contact</code>")
                .doesNotContain("127.0.0.1:8080/demo/search")
                .doesNotContain("127.0.0.1:8080/demo/contact");
    }

    @Nested
    class Escaping {

        @Test
        void reflectedPayloadIsEscapedNotRendered() {
            String payload = "<script>xss_0123456789abcdef</script>";
            String html = render(List.of(new Finding("Reflected XSS", Severity.HIGH, Finding.A03,
                    "http://test.com/search?q=\"><img src=x onerror=alert(1)>",
                    "The payload '" + payload + "' was returned unescaped in the response.", "Escape output")));

            assertThat(html).doesNotContain(payload)
                    .doesNotContain("<img src=x")
                    .contains("&lt;script&gt;xss_0123456789abcdef&lt;/script&gt;")
                    .contains("&lt;img src=x onerror=alert(1)&gt;");
        }

        @Test
        void targetNameAndUrlAreEscaped() {
            var report = com.samahith.scanner.scan.ScanReport.of(java.util.UUID.randomUUID(), "<b>t</b>",
                    "http://x/<script>", java.time.Instant.EPOCH, java.time.Instant.EPOCH, List.of("http://x/<i>"),
                    0, List.of(), "2.0.0");

            assertThat(RENDERER.render(report)).doesNotContain("<b>t</b>", "<script>", "<i>");
        }
    }
}
