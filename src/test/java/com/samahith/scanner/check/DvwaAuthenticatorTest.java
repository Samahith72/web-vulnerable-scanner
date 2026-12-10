package com.samahith.scanner.check;

import static org.assertj.core.api.Assertions.assertThat;

import com.samahith.scanner.TestHttp;
import com.samahith.scanner.http.ScanHttpClient;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DvwaAuthenticatorTest {

    @StartStop
    final MockWebServer server = new MockWebServer();

    private String validPassword = "password";

    /** A tiny DVWA: login.php with a user_token, index.php only with the session cookie. */
    @BeforeEach
    void dvwa() {
        server.setDispatcher(TestHttp.dispatcher(req -> {
            String path = req.getUrl().encodedPath();
            String cookie = req.getHeaders().get("Cookie");
            boolean session = cookie != null && cookie.contains("PHPSESSID=s1");
            if (path.equals("/dvwa/login.php") && req.getMethod().equals("GET")) {
                return new MockResponse.Builder()
                        .addHeader("Content-Type", "text/html")
                        .addHeader("Set-Cookie", "PHPSESSID=s1; Path=/")
                        .body("<form method=post><input name=username><input type=password name=password>"
                                + "<input type=hidden name=user_token value='tok42'></form>")
                        .build();
            }
            if (path.equals("/dvwa/login.php")) {
                String body = req.getBody().utf8();
                boolean ok = session && body.contains("user_token=tok42") && body.contains("password=" + validPassword);
                return new MockResponse.Builder().code(302)
                        .addHeader("Location", ok ? "index.php" : "login.php").build();
            }
            if (path.equals("/dvwa/index.php") && session) {
                return TestHttp.html("<h1>Welcome</h1>");
            }
            return new MockResponse.Builder().code(302).addHeader("Location", "login.php").build();
        }));
    }

    private DvwaAuthenticator.Result login(String password) {
        try (ScanHttpClient http = TestHttp.clientFor(server.url("/dvwa/").uri())) {
            return new DvwaAuthenticator().login(http, server.url("/dvwa/").uri(), "admin", password);
        }
    }

    @Test
    void logsInWithTokenAndSessionCookie() throws Exception {
        DvwaAuthenticator.Result result = login("password");

        assertThat(result.success()).isTrue();
        server.takeRequest(); // GET login.php
        RecordedRequest post = server.takeRequest();
        assertThat(post.getMethod()).isEqualTo("POST");
        assertThat(post.getBody().utf8()).contains("username=admin", "user_token=tok42", "Login=Login");
        assertThat(post.getHeaders().get("Cookie")).contains("PHPSESSID=s1");
    }

    @Test
    void reportsRejectedLogin() {
        validPassword = "something-else";

        DvwaAuthenticator.Result result = login("password");

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("rejected");
    }
}
