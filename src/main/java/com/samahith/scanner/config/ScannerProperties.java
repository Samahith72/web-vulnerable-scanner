package com.samahith.scanner.config;

import java.time.Duration;
import java.util.List;

import com.samahith.scanner.target.AuthType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * All scanner settings, bound from the {@code scanner.*} properties.
 *
 * @param targets              the only sites the scanner will ever scan
 * @param maxPages             upper bound on pages crawled per scan
 * @param maxConcurrentScans   scans allowed to run at the same time
 * @param maxQueuedScans       accepted scans allowed to wait for a free slot; beyond that the scanner is busy
 * @param retainedScans        finished scans kept in memory
 * @param allowPrivateNetworks allow targets on private/loopback/link-local addresses;
 *                             for local development against e.g. DVWA only, never in public hosting
 * @param http                 HTTP client limits
 * @param rateLimit            per-client scan rate limit
 */
@ConfigurationProperties("scanner")
public record ScannerProperties(
        @DefaultValue List<Target> targets,
        @DefaultValue("30") int maxPages,
        @DefaultValue("2") int maxConcurrentScans,
        @DefaultValue("4") int maxQueuedScans,
        @DefaultValue("50") int retainedScans,
        @DefaultValue("false") boolean allowPrivateNetworks,
        @DefaultValue Http http,
        @DefaultValue RateLimit rateLimit) {

    /**
     * One allowed scan target.
     *
     * @param name         identifier used by the UI dropdown and the API
     * @param url          start URL; the crawler stays within its directory. Ignored when {@code demo} is true
     * @param auth         {@code none} or {@code dvwa}
     * @param demo         scan the built-in demo site served by this application at /demo/
     * @param username     login user for {@code auth: dvwa}
     * @param password     login password for {@code auth: dvwa}
     * @param excludePaths path substrings the crawler and form checks must never touch
     * @param description  shown in the UI
     */
    public record Target(
            String name,
            String url,
            @DefaultValue("none") AuthType auth,
            @DefaultValue("false") boolean demo,
            @DefaultValue("admin") String username,
            @DefaultValue("password") String password,
            @DefaultValue List<String> excludePaths,
            @DefaultValue("") String description) {
    }

    /**
     * @param connectTimeout TCP connect timeout per request
     * @param requestTimeout total time allowed for one request
     * @param scanTimeout    time budget for a whole scan
     * @param maxBodySize    response bytes read per request; the rest is discarded
     * @param maxRedirects   redirects followed per request (each one re-checked against the policy)
     */
    public record Http(
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("10s") Duration requestTimeout,
            @DefaultValue("90s") Duration scanTimeout,
            @DefaultValue("2MB") DataSize maxBodySize,
            @DefaultValue("5") int maxRedirects) {
    }

    /**
     * @param maxScans         scans one client may start per window
     * @param window           length of the rate-limit window
     * @param clientIpHeader   header the trusted proxies append the client address to, e.g.
     *                         X-Forwarded-For; empty means the TCP peer address
     * @param trustedProxyHops proxies in front of the app that append to that header; the
     *                         client is the entry this many places from the right
     */
    public record RateLimit(
            @DefaultValue("5") int maxScans,
            @DefaultValue("10m") Duration window,
            @DefaultValue("") String clientIpHeader,
            @DefaultValue("1") int trustedProxyHops) {
    }
}
