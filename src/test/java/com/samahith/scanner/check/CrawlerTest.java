package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.Map;

import com.samahith.scanner.TestHttp;
import com.samahith.scanner.http.ScanHttpClient;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import mockwebserver3.junit5.StartStop;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Port of tests/test_crawler.py, plus session, logout and path-prefix tests. */
class CrawlerTest {

    @Nested
    class IsInternalLink {

        @Test
        void relativeLinkIsInternal() {
            assertThat(Crawler.isInternalLink("http://test.com", "/about")).isTrue();
        }

        @Test
        void sameDomainIsInternal() {
            assertThat(Crawler.isInternalLink("http://test.com", "http://test.com/contact")).isTrue();
        }

        @Test
        void externalDomainIsNotInternal() {
            assertThat(Crawler.isInternalLink("http://test.com", "http://evil.com/page")).isFalse();
        }

        @Test
        void linkOutsideTargetPathIsNotInternal() {
            assertThat(Crawler.isInternalLink("http://test.com/app/", "/admin/")).isFalse();
            assertThat(Crawler.isInternalLink("http://test.com/app/", "page2")).isTrue();
            assertThat(Crawler.isInternalLink("http://test.com/app/", "../admin/")).isFalse();
        }
    }

    @Nested
    class ExtractForms {

        @Test
        void extractsFormFields() {
            String html = """
                    <form action="/login" method="post">
                        <input name="username" type="text">
                        <input name="password" type="password">
                    </form>
                    """;

            List<HtmlForm> forms = Crawler.extractForms(Jsoup.parse(html), "http://test.com/login-page");

            assertThat(forms).hasSize(1);
            assertThat(forms.get(0).action()).isEqualTo("/login");
            assertThat(forms.get(0).method()).isEqualTo("post");
            assertThat(forms.get(0).fields()).hasSize(2);
        }
    }

    @Nested
    class Crawl {

        @StartStop
        final MockWebServer server = new MockWebServer();

        private CrawlResult crawl(int maxPages) {
            try (ScanHttpClient http = TestHttp.clientFor(server)) {
                return new Crawler().crawl(http, server.url("/").uri(), maxPages);
            }
        }

        @Test
        void crawlsLinkedInternalPages() {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/", TestHttp.html("<html><body><a href=\"/about\">About</a></body></html>"),
                    "/about", TestHttp.html("""
                            <html><body>
                                <form action="/subscribe" method="get">
                                    <input name="email" type="text">
                                </form>
                            </body></html>
                            """))));

            CrawlResult result = crawl(5);

            assertThat(result.visitedPages()).contains(server.url("/").toString(), server.url("/about").toString());
            assertThat(result.forms()).hasSize(1);
            assertThat(result.forms().get(0).action()).isEqualTo("/subscribe");
        }

        @Test
        void doesNotFollowExternalLinks() {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/", TestHttp.html("<html><body><a href=\"http://evil.com/page\">External</a></body></html>"))));

            CrawlResult result = crawl(5);

            assertThat(result.visitedPages()).hasSize(1).doesNotContain("http://evil.com/page");
        }

        @Test
        void skipsLogoutLinks() {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/", TestHttp.html("""
                            <a href="/logout.php">Log out</a>
                            <a href="/account?action=signout">Sign out</a>
                            <a href="/about">About</a>
                            """),
                    "/about", TestHttp.html("<p>about</p>"))));

            CrawlResult result = crawl(10);

            assertThat(result.visitedPages()).containsExactly(server.url("/").toString(), server.url("/about").toString());
        }

        @Test
        void skipsExcludedPaths() throws Exception {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/", TestHttp.html("<a href=\"/setup.php\">Reset DB</a><a href=\"/about\">About</a>"),
                    "/about", TestHttp.html("<p>about</p>"))));

            try (ScanHttpClient http = TestHttp.clientFor(server)) {
                CrawlResult result = new Crawler(List.of("setup.php")).crawl(http, server.url("/").uri(), 10);
                assertThat(result.visitedPages()).noneMatch(p -> p.contains("setup.php"));
            }
        }

        @Test
        void staysWithinTargetPathPrefix() {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/app/", TestHttp.html("<a href=\"/admin/\">Admin</a><a href=\"page2\">Next</a><a href=\"../secret\">x</a>"),
                    "/app/page2", TestHttp.html("<p>two</p>"),
                    "/admin/", TestHttp.html("<p>admin</p>"))));

            CrawlResult result;
            try (ScanHttpClient http = TestHttp.clientFor(server.url("/app/").uri())) {
                result = new Crawler().crawl(http, server.url("/app/").uri(), 10);
            }

            assertThat(result.visitedPages())
                    .containsExactly(server.url("/app/").toString(), server.url("/app/page2").toString());
        }

        @Test
        void respectsMaxPages() {
            server.setDispatcher(TestHttp.dispatcher(req -> {
                int n = Integer.parseInt(req.getUrl().queryParameter("n") == null ? "0" : req.getUrl().queryParameter("n"));
                return TestHttp.html("<a href=\"/?n=" + (n + 1) + "\">next</a>");
            }));

            assertThat(crawl(3).visitedPages()).hasSize(3);
        }

        @Test
        void usesTheScanSessionCookies() throws Exception {
            server.setDispatcher(TestHttp.dispatcher(req -> {
                String cookie = req.getHeaders().get("Cookie");
                if ("/".equals(req.getUrl().encodedPath())) {
                    return new MockResponse.Builder()
                            .addHeader("Content-Type", "text/html")
                            .addHeader("Set-Cookie", "PHPSESSID=abc123; Path=/")
                            .body("<a href=\"/private\">Private</a>")
                            .build();
                }
                if ("/private".equals(req.getUrl().encodedPath()) && cookie != null && cookie.contains("PHPSESSID=abc123")) {
                    return TestHttp.html("<form method=\"post\" action=\"save\"><input name=\"x\"></form>");
                }
                return new MockResponse.Builder().code(302).addHeader("Location", "/login").build();
            }));

            CrawlResult result = crawl(5);

            assertThat(result.forms()).hasSize(1);
            server.takeRequest();
            RecordedRequest second = server.takeRequest();
            assertThat(second.getHeaders().get("Cookie")).contains("PHPSESSID=abc123");
        }

        @Test
        void formPageIsTheUrlActuallyServed() {
            server.setDispatcher(TestHttp.routes(Map.of(
                    "/", new MockResponse.Builder().code(302).addHeader("Location", "/sub/page").build(),
                    "/sub/page", TestHttp.html("<form action=\"search\"><input name=\"q\"></form>"))));

            CrawlResult result = crawl(5);

            assertThat(result.forms()).hasSize(1);
            assertThat(result.forms().get(0).actionUri()).contains(URI.create(server.url("/sub/search").toString()));
        }
    }
}
