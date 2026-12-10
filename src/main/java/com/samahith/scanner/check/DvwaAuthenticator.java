package com.samahith.scanner.check;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import com.samahith.scanner.http.HttpResult;
import com.samahith.scanner.http.ScanHttpClient;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * Logs in to DVWA. The session cookie lands in the scan's cookie store, so the crawler
 * and every check that follows run authenticated.
 */
public class DvwaAuthenticator {

    /** Outcome of a login attempt. */
    public record Result(boolean success, String message) {
    }

    /**
     * DVWA protects its login form with a CSRF token (user_token): fetch the form first,
     * then post the credentials with the token.
     *
     * @param base the DVWA URL; login.php is resolved relative to its directory
     */
    public Result login(ScanHttpClient http, URI base, String username, String password) {
        URI loginUri = base.resolve("login.php");
        try {
            HttpResult page = http.get(loginUri);
            Element tokenInput = Jsoup.parse(page.body()).selectFirst("input[name=user_token]");
            String userToken = tokenInput == null ? "" : tokenInput.attr("value");

            Map<String, String> form = new LinkedHashMap<>();
            form.put("username", username == null ? "" : username);
            form.put("password", password == null ? "" : password);
            form.put("Login", "Login");
            form.put("user_token", userToken);
            HttpResult result = http.postForm(loginUri, form);

            // DVWA redirects to index.php on success and back to login.php on failure.
            String finalPath = result.uri().getPath() == null ? "" : result.uri().getPath();
            String location = result.headers().firstValue("Location").orElse("");
            boolean backAtLogin = finalPath.endsWith("login.php") && (!result.isRedirect() || location.contains("login.php"));
            if (result.status() >= 400 || backAtLogin) {
                return new Result(false, "DVWA login at " + loginUri + " was rejected (HTTP " + result.status() + ")");
            }
            return new Result(true, "Logged in to DVWA as " + username);
        } catch (IOException e) {
            return new Result(false, "DVWA login at " + loginUri + " failed: " + e.getMessage());
        }
    }
}
