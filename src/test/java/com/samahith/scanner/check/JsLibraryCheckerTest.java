package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.samahith.scanner.TestHttp;
import com.samahith.scanner.http.ScanHttpClient;
import mockwebserver3.MockWebServer;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Port of tests/test_js_check.py, plus version ranges, aliases and end-of-life. */
class JsLibraryCheckerTest {

    private static final JsVulnerabilityDatabase DB = JsVulnerabilityDatabase.loadDefault();

    private static List<Finding> findingsFor(String scriptSrc) {
        String html = "<html><script src=\"" + scriptSrc + "\"></script></html>";
        return new JsLibraryChecker(DB).checkPages(List.of(new CrawlResult.CrawledPage("http://test.com/page", html)));
    }

    @Nested
    class ExtractScripts {

        @Test
        void extractsVersionedScript() {
            List<JsLibraryChecker.DetectedScript> scripts = JsLibraryChecker.extractScripts(
                    "<html><script src=\"/js/jquery-1.8.3.min.js\"></script></html>", "http://test.com");

            assertThat(scripts).hasSize(1);
            assertThat(scripts.get(0).name()).isEqualTo("jquery");
            assertThat(scripts.get(0).version()).isEqualTo("1.8.3");
        }

        @Test
        void ignoresUnversionedScripts() {
            assertThat(JsLibraryChecker.extractScripts("<html><script src=\"/js/app.js\"></script></html>",
                    "http://test.com")).isEmpty();
        }

        @Test
        void extractsMultipleScripts() {
            List<JsLibraryChecker.DetectedScript> scripts = JsLibraryChecker.extractScripts("""
                    <html>
                        <script src="/js/jquery-3.4.1.min.js"></script>
                        <script src="/js/bootstrap-4.3.1.min.js"></script>
                    </html>
                    """, "http://test.com");

            assertThat(scripts).hasSize(2)
                    .extracting(JsLibraryChecker.DetectedScript::name).contains("jquery", "bootstrap");
        }

        @Test
        void resolvesSrcAgainstThePage() {
            List<JsLibraryChecker.DetectedScript> scripts = JsLibraryChecker.extractScripts(
                    "<script src=\"js/jquery-1.8.3.min.js\"></script>", "http://test.com/shop/index.html");

            assertThat(scripts.get(0).src()).isEqualTo("http://test.com/shop/js/jquery-1.8.3.min.js");
        }

        @Test
        void readsVersionsFromCdnPaths() {
            List<JsLibraryChecker.DetectedScript> scripts = JsLibraryChecker.extractScripts("""
                    <script src="https://cdnjs.cloudflare.com/ajax/libs/jquery/1.12.4/jquery.min.js"></script>
                    <script src="https://cdn.jsdelivr.net/npm/bootstrap@4.1.0/dist/js/bootstrap.min.js"></script>
                    """, "http://test.com/");

            assertThat(scripts).extracting(s -> s.name() + "@" + s.version())
                    .containsExactly("jquery@1.12.4", "bootstrap@4.1.0");
        }
    }

    @Nested
    class CheckJsLibraries {

        @StartStop
        final MockWebServer server = new MockWebServer();

        private List<Finding> check(List<String> pages) {
            try (ScanHttpClient http = TestHttp.clientFor(server)) {
                return new JsLibraryChecker(DB).check(http, pages);
            }
        }

        @Test
        void detectsVulnerableJquery() {
            server.setDispatcher(TestHttp.routes(Map.of("/page",
                    TestHttp.html("<html><script src=\"/js/jquery-1.8.3.min.js\"></script></html>"))));

            List<Finding> findings = check(List.of(server.url("/page").toString()));

            assertThat(findings).hasSize(1);
            assertThat(findings.get(0).check()).isEqualTo("Outdated JS Library");
            assertThat(findings.get(0).severity()).isEqualTo(Severity.HIGH);
            assertThat(findings.get(0).description()).contains("jquery").contains("1.8.3");
        }

        @Test
        void noFindingForUnknownLibrary() {
            server.setDispatcher(TestHttp.routes(Map.of("/page",
                    TestHttp.html("<html><script src=\"/js/myapp-1.0.0.js\"></script></html>"))));

            assertThat(check(List.of(server.url("/page").toString()))).isEmpty();
        }

        @Test
        void noDuplicateFindingsAcrossPages() {
            // The same library on several pages is reported once.
            var page = TestHttp.html("<html><script src=\"/js/jquery-1.8.3.min.js\"></script></html>");
            server.setDispatcher(TestHttp.routes(Map.of("/page1", page, "/page2", page)));

            assertThat(check(List.of(server.url("/page1").toString(), server.url("/page2").toString()))).hasSize(1);
        }

        @Test
        void emptyPagesList() {
            assertThat(check(List.of())).isEmpty();
        }
    }

    @Nested
    class VersionRanges {

        @ParameterizedTest(name = "{0} {1} -> {2}")
        @CsvSource(delimiter = '|', value = {
                "jquery    | 1.8.3  | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358 CVE-2015-9251 CVE-2012-6708",
                "jquery    | 1.9.0  | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358 CVE-2015-9251",
                "jquery    | 1.12.4 | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358 CVE-2015-9251",
                "jquery    | 2.2.4  | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358 CVE-2015-9251",
                "jquery    | 3.0.0  | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358",
                "jquery    | 3.3.1  | CVE-2020-11022 CVE-2020-11023 CVE-2019-11358",
                "jquery    | 3.4.0  | CVE-2020-11022 CVE-2020-11023",
                "jquery    | 3.4.1  | CVE-2020-11022 CVE-2020-11023",
                "jquery    | 3.5.0  | ''",
                "jquery    | 3.7.1  | ''",
                "bootstrap | 3.3.7  | CVE-2019-8331 CVE-2018-14040",
                "bootstrap | 3.4.0  | CVE-2019-8331",
                "bootstrap | 3.4.1  | ''",
                "bootstrap | 4.0.0  | CVE-2019-8331 CVE-2018-14040",
                "bootstrap | 4.1.2  | CVE-2019-8331",
                "bootstrap | 4.3.0  | CVE-2019-8331",
                "bootstrap | 4.3.1  | ''",
                "bootstrap | 5.3.3  | ''",
                "angularjs | 1.7.9  | CVE-2020-7676",
                "angularjs | 1.8.0  | ''",
        })
        void advisoriesMatchVersionRanges(String library, String version, String expected) {
            JsVulnerabilityDatabase.Library lib = DB.lookup(library).orElseThrow();
            List<String> ids = DB.advisoriesFor(lib, version).stream().map(JsVulnerabilityDatabase.Advisory::id).toList();

            List<String> want = expected.isBlank() ? List.of() : List.of(expected.trim().split("\\s+"));
            assertThat(ids).containsExactlyInAnyOrderElementsOf(want);
        }

        @Test
        void versionsCompareNumerically() {
            assertThat(JsVulnerabilityDatabase.Version.compare("1.12.4", "1.9.0")).isPositive();
            assertThat(JsVulnerabilityDatabase.Version.compare("3.4", "3.4.0")).isZero();
            assertThat(JsVulnerabilityDatabase.Version.compare("2.2.4", "3.0.0")).isNegative();
        }

        @Test
        void unlistedPatchReleasesAreStillCaught() {
            // The old exact-version table missed releases it did not list, such as 3.3.1 -> 3.3.2.
            assertThat(findingsFor("/js/jquery-3.3.2.min.js")).hasSize(1);
        }

        @Test
        void outdatedFindingListsEveryMatchingCve() {
            Finding f = findingsFor("/js/jquery-1.12.4.min.js").get(0);

            assertThat(f.description()).contains("CVE-2020-11022", "CVE-2020-11023", "CVE-2019-11358", "CVE-2015-9251")
                    .doesNotContain("CVE-2012-6708");
            assertThat(f.url()).isEqualTo("http://test.com/js/jquery-1.12.4.min.js");
        }
    }

    @Nested
    class AngularJs {

        @Test
        void angularFileNameMapsToAngularjsEntry() {
            assertThat(JsLibraryChecker.extractScripts("<script src=\"/js/angular-1.7.5.min.js\"></script>",
                    "http://test.com").get(0).name()).isEqualTo("angular");
            assertThat(DB.lookup("angular")).get().extracting(JsVulnerabilityDatabase.Library::name).isEqualTo("angularjs");
        }

        @Test
        void oldAngularjsGetsCveAndEndOfLifeFindings() {
            List<Finding> findings = findingsFor("/js/angular-1.7.5.min.js");

            assertThat(findings).extracting(Finding::check)
                    .containsExactlyInAnyOrder("Outdated JS Library", "End-of-life JS Library");
            assertThat(findings.get(0).description()).contains("CVE-2020-7676");
        }

        @Test
        void latestAngularjsIsStillEndOfLife() {
            List<Finding> findings = findingsFor("/js/angular.js-1.8.3.min.js");

            assertThat(findings).singleElement().satisfies(f -> {
                assertThat(f.check()).isEqualTo("End-of-life JS Library");
                assertThat(f.severity()).isEqualTo(Severity.MEDIUM);
            });
        }

        @Test
        void modernAngularIsNotMistakenForAngularjs() {
            assertThat(findingsFor("/js/angular-17.0.0.js")).isEmpty();
        }
    }
}
