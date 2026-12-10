package com.samahith.scanner.http;

import java.time.Duration;

import com.samahith.scanner.config.ScannerProperties;

/**
 * Limits for one scan's HTTP client.
 */
public record HttpSettings(
        Duration connectTimeout,
        Duration requestTimeout,
        Duration scanTimeout,
        long maxBodyBytes,
        int maxRedirects) {

    public static HttpSettings from(ScannerProperties.Http http) {
        return new HttpSettings(http.connectTimeout(), http.requestTimeout(), http.scanTimeout(),
                http.maxBodySize().toBytes(), http.maxRedirects());
    }

    public static HttpSettings defaults() {
        return new HttpSettings(Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(90),
                2 * 1024 * 1024, 5);
    }
}
