package com.samahith.scanner.http;

import java.net.URI;
import java.net.http.HttpHeaders;
import java.util.Locale;

/**
 * A response as the scanner saw it.
 *
 * @param uri     the URL of the final response (after any redirects that were followed)
 * @param status  HTTP status code
 * @param headers response headers
 * @param body    response body, truncated to the configured maximum size
 */
public record HttpResult(URI uri, int status, HttpHeaders headers, String body) {

    public boolean isHtml() {
        return headers.firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT).contains("text/html");
    }

    public boolean isRedirect() {
        return status >= 300 && status < 400;
    }
}
