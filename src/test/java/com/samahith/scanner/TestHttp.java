package com.samahith.scanner;

import java.net.URI;
import java.util.Map;
import java.util.function.Function;

import com.samahith.scanner.http.HttpSettings;
import com.samahith.scanner.http.ScanHttpClient;
import com.samahith.scanner.http.UrlPolicy;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/** Helpers for tests that talk to a MockWebServer. */
public final class TestHttp {

    private TestHttp() {
    }

    /**
     * A scan client for a target on the mock server. MockWebServer listens on loopback, so the
     * policy allows private addresses here; the policy itself is tested in UrlPolicyTest.
     */
    public static ScanHttpClient clientFor(URI target) {
        return new ScanHttpClient(new UrlPolicy(target, false, true, java.net.InetAddress::getAllByName),
                HttpSettings.defaults());
    }

    public static ScanHttpClient clientFor(MockWebServer server) {
        return clientFor(server.url("/").uri());
    }

    public static MockResponse html(String body) {
        return new MockResponse.Builder()
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .body(body)
                .build();
    }

    public static MockResponse notFound() {
        return new MockResponse.Builder().code(404).body("not found").build();
    }

    /** Serves fixed responses by path (without query string); anything else is a 404. */
    public static Dispatcher routes(Map<String, MockResponse> byPath) {
        return dispatcher(req -> byPath.getOrDefault(req.getUrl().encodedPath(), notFound()));
    }

    public static Dispatcher dispatcher(Function<RecordedRequest, MockResponse> handler) {
        return new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                return handler.apply(request);
            }
        };
    }
}
