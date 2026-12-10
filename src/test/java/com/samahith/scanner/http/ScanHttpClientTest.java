package com.samahith.scanner.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Map;

import com.samahith.scanner.TestHttp;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.Test;

class ScanHttpClientTest {

    @StartStop
    final MockWebServer server = new MockWebServer();

    private static MockResponse redirect(String location) {
        return new MockResponse.Builder().code(302).addHeader("Location", location).build();
    }

    @Test
    void followsInScopeRedirectsItself() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of(
                "/a", redirect("/b"),
                "/b", TestHttp.html("final"))));

        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            HttpResult result = http.get(server.url("/a").uri());

            assertThat(result.status()).isEqualTo(200);
            assertThat(result.body()).isEqualTo("final");
            assertThat(result.uri().getPath()).isEqualTo("/b");
        }
    }

    @Test
    void neverFollowsRedirectsToTheMetadataAddress() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of("/", redirect("http://169.254.169.254/latest/meta-data/"))));

        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            HttpResult result = http.get(server.url("/").uri());

            assertThat(result.status()).isEqualTo(302);
            assertThat(server.getRequestCount()).isEqualTo(1);
        }
    }

    @Test
    void neverFollowsRedirectsOutsideTheTargetPath() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of(
                "/app/", redirect("/admin/"),
                "/admin/", TestHttp.html("admin"))));

        try (ScanHttpClient http = TestHttp.clientFor(server.url("/app/").uri())) {
            HttpResult result = http.get(server.url("/app/").uri());

            assertThat(result.status()).isEqualTo(302);
            assertThat(server.getRequestCount()).isEqualTo(1);
        }
    }

    @Test
    void redirectLoopsStopAtTheLimit() throws Exception {
        server.setDispatcher(TestHttp.dispatcher(req -> redirect("/loop")));

        try (ScanHttpClient http = TestHttp.clientFor(server)) {
            HttpResult result = http.get(server.url("/loop").uri());

            assertThat(result.status()).isEqualTo(302);
            assertThat(server.getRequestCount()).isEqualTo(HttpSettings.defaults().maxRedirects() + 1);
        }
    }

    @Test
    void loopbackServerIsBlockedWithoutTheOptIn() {
        URI target = server.url("/").uri();
        UrlPolicy strict = new UrlPolicy(target, false, false, InetAddress::getAllByName);

        try (ScanHttpClient http = new ScanHttpClient(strict, HttpSettings.defaults())) {
            assertThatThrownBy(() -> http.get(target)).isInstanceOf(PolicyViolationException.class);
        }
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void responseBodyIsCapped() throws Exception {
        server.setDispatcher(TestHttp.routes(Map.of("/big", TestHttp.html("x".repeat(10_000)))));
        HttpSettings small = new HttpSettings(Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(30), 1000, 5);

        try (ScanHttpClient http = new ScanHttpClient(
                new UrlPolicy(server.url("/").uri(), false, true, InetAddress::getAllByName), small)) {
            assertThat(http.get(server.url("/big").uri()).body()).hasSize(1000);
        }
    }

    @Test
    void stopsWhenTheScanBudgetIsSpent() {
        HttpSettings spent = new HttpSettings(Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofMillis(-1), 1000, 5);

        try (ScanHttpClient http = new ScanHttpClient(
                new UrlPolicy(server.url("/").uri(), false, true, InetAddress::getAllByName), spent)) {
            assertThatThrownBy(() -> http.get(server.url("/").uri())).isInstanceOf(ScanTimeoutException.class);
        }
    }

    @Test
    void cookiesAreNotSharedBetweenScans() throws Exception {
        server.setDispatcher(TestHttp.dispatcher(req -> new MockResponse.Builder()
                .addHeader("Set-Cookie", "sid=one; Path=/").body("ok").build()));

        try (ScanHttpClient first = TestHttp.clientFor(server)) {
            first.get(server.url("/").uri());
            first.get(server.url("/").uri());
        }
        try (ScanHttpClient second = TestHttp.clientFor(server)) {
            second.get(server.url("/").uri());
        }

        server.takeRequest();
        assertThat(server.takeRequest().getHeaders().get("Cookie")).isEqualTo("sid=one");
        assertThat(server.takeRequest().getHeaders().get("Cookie")).isNull();
    }
}
