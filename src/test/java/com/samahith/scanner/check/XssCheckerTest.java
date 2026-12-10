package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.samahith.scanner.TestHttp;
import com.samahith.scanner.http.ScanHttpClient;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.Test;

/** Port of tests/test_xss_check.py, plus the page-relative action fix and the random marker. */
class XssCheckerTest {

    @StartStop
    final MockWebServer server = new MockWebServer();

    private final XssChecker checker = new XssChecker("xss_test_marker");

    private HtmlForm form(String action, String method) {
        return new HtmlForm(server.url("/page").toString(), action, method, List.of(new FormField("input", "text")));
    }

    private List<Finding> check(List<HtmlForm> forms) {
        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            return checker.check(http, forms);
        }
    }

    @Test
    void detectsReflectedXss() {
        // The response contains the payload unescaped.
        server.setDispatcher(TestHttp.routes(Map.of("/search", TestHttp.html("<html>" + checker.payload() + "</html>"))));

        List<Finding> findings = check(List.of(form("/search", "get")));

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).check()).isEqualTo("Reflected XSS");
        assertThat(findings.get(0).severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void noFindingWhenPayloadEscaped() {
        server.setDispatcher(TestHttp.routes(Map.of("/search",
                TestHttp.html("<html>&lt;script&gt;xss_test_marker&lt;/script&gt;</html>"))));

        assertThat(check(List.of(form("/search", "get")))).isEmpty();
    }

    @Test
    void postFormTested() throws Exception {
        server.setDispatcher(TestHttp.dispatcher(req -> "POST".equals(req.getMethod())
                ? TestHttp.html("<html>" + checker.payload() + "</html>")
                : TestHttp.notFound()));

        assertThat(check(List.of(form("/submit", "post")))).hasSize(1);
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getBody().utf8()).startsWith("input=%3Cscript%3Exss_test_marker");
    }

    @Test
    void emptyFormsList() {
        assertThat(check(List.of())).isEmpty();
    }

    @Test
    void relativeActionResolvesAgainstThePageNotTheSiteRoot() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of("/shop/search", TestHttp.html(checker.payload()))));
        HtmlForm nested = new HtmlForm(server.url("/shop/index.html").toString(), "search", "get",
                List.of(new FormField("q", "text")));

        List<Finding> findings = check(List.of(nested));

        assertThat(findings).hasSize(1);
        assertThat(server.takeRequest().getUrl().encodedPath()).isEqualTo("/shop/search");
    }

    @Test
    void emptyActionSubmitsToThePageItself() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of("/page", TestHttp.html(checker.payload()))));

        assertThat(check(List.of(form("", "get")))).hasSize(1);
        assertThat(server.takeRequest().getUrl().encodedPath()).isEqualTo("/page");
    }

    @Test
    void formsWithPasswordFieldsAreNotSubmitted() {
        HtmlForm changePassword = new HtmlForm(server.url("/csrf/").toString(), "", "get", List.of(
                new FormField("password_new", "password"), new FormField("password_conf", "password")));

        assertThat(check(List.of(changePassword))).isEmpty();
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void csrfTokenValueIsPreserved() throws Exception {
        server.setDispatcher(TestHttp.dispatcher(req -> TestHttp.html("ok")));
        HtmlForm withToken = new HtmlForm(server.url("/page").toString(), "/save", "post", List.of(
                new FormField("comment", "text"), new FormField("user_token", "hidden", "tok123")));

        check(List.of(withToken));

        assertThat(server.takeRequest().getBody().utf8()).contains("user_token=tok123");
    }

    @Test
    void sameFormOnSeveralPagesIsSubmittedOnce() {
        server.setDispatcher(TestHttp.dispatcher(req -> TestHttp.html(checker.payload())));
        HtmlForm a = new HtmlForm(server.url("/a").toString(), "/search", "get", List.of(new FormField("q", "text")));
        HtmlForm b = new HtmlForm(server.url("/b").toString(), "/search", "get", List.of(new FormField("q", "text")));

        assertThat(check(List.of(a, b))).hasSize(1);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void randomMarkerDiffersPerScan() {
        XssChecker first = XssChecker.withRandomMarker(new Crawler());
        XssChecker second = XssChecker.withRandomMarker(new Crawler());

        assertThat(first.payload()).startsWith("<script>xss_").endsWith("</script>");
        assertThat(first.payload()).isNotEqualTo(second.payload());
    }
}
