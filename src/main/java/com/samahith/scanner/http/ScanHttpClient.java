package com.samahith.scanner.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.samahith.scanner.ScannerApplication;

/**
 * The HTTP client of one scan.
 *
 * <ul>
 *   <li>Its own {@link CookieManager}, so a login carries over to the crawl and every check
 *       and never leaks between scans.</li>
 *   <li>Automatic redirects are off. Redirects are followed by hand, and each hop is
 *       checked against the {@link UrlPolicy} first.</li>
 *   <li>Connect, request and whole-scan timeouts, and a cap on bytes read per response.</li>
 *   <li>The policy's address rule also applies when the client resolves the host to connect
 *       ({@link ScanAddressGuard}), so DNS rebinding cannot swap in a forbidden address.</li>
 * </ul>
 */
public class ScanHttpClient implements AutoCloseable {

    private static final String USER_AGENT = "web-vulnerable-scanner/" + ScannerApplication.VERSION + " (educational)";
    private static final Pattern CHARSET = Pattern.compile("charset=\"?([\\w.:-]+)", Pattern.CASE_INSENSITIVE);

    private final HttpClient client;
    private final ExecutorService executor;
    private final UrlPolicy policy;
    private final HttpSettings settings;
    private final Instant deadline;

    public ScanHttpClient(UrlPolicy policy, HttpSettings settings) {
        this.policy = policy;
        this.settings = settings;
        this.deadline = Instant.now().plus(settings.scanTimeout());
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.client = HttpClient.newBuilder()
                .executor(ScanAddressGuard.propagating(policy::permits, executor))
                .followRedirects(HttpClient.Redirect.NEVER)
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
                .connectTimeout(settings.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public UrlPolicy policy() {
        return policy;
    }

    public boolean deadlinePassed() {
        return Instant.now().isAfter(deadline);
    }

    public HttpResult get(URI uri) throws IOException {
        return send("GET", uri, null);
    }

    /** GET with the given parameters appended to the URL's query string. */
    public HttpResult get(URI uri, Map<String, String> params) throws IOException {
        if (params.isEmpty()) {
            return get(uri);
        }
        String base = uri.toString();
        int hash = base.indexOf('#');
        if (hash >= 0) {
            base = base.substring(0, hash);
        }
        String sep = uri.getRawQuery() == null ? "?" : "&";
        return get(URI.create(base + sep + encode(params)));
    }

    /** POST as application/x-www-form-urlencoded. */
    public HttpResult postForm(URI uri, Map<String, String> params) throws IOException {
        return send("POST", uri, encode(params));
    }

    private HttpResult send(String method, URI uri, String formBody) throws IOException {
        URI current = uri;
        String currentMethod = method;
        String currentBody = formBody;
        for (int hop = 0; ; hop++) {
            HttpResult result = sendOnce(currentMethod, current, currentBody);
            if (!result.isRedirect() || hop >= settings.maxRedirects()) {
                return result;
            }
            String location = result.headers().firstValue("Location").orElse(null);
            if (location == null) {
                return result;
            }
            URI next;
            try {
                next = current.resolve(location.trim());
            } catch (IllegalArgumentException e) {
                return result;
            }
            if (!policy.inScope(next)) {
                // Never follow a redirect off the target; report the redirect response itself.
                return result;
            }
            if (result.status() != 307 && result.status() != 308) {
                currentMethod = "GET";
                currentBody = null;
            }
            current = next;
        }
    }

    private HttpResult sendOnce(String method, URI uri, String formBody) throws IOException {
        if (deadlinePassed()) {
            throw new ScanTimeoutException();
        }
        policy.check(uri);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(settings.requestTimeout())
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8");
        if (formBody != null) {
            request.header("Content-Type", "application/x-www-form-urlencoded")
                    .method(method, HttpRequest.BodyPublishers.ofString(formBody));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<InputStream> response;
        try {
            HttpRequest built = request.build();
            response = ScanAddressGuard.with(policy::permits,
                    () -> client.send(built, HttpResponse.BodyHandlers.ofInputStream()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
        byte[] bytes;
        try (InputStream in = response.body()) {
            bytes = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, settings.maxBodyBytes()));
        }
        return new HttpResult(uri, response.statusCode(), response.headers(),
                new String(bytes, charsetOf(response.headers())));
    }

    private static Charset charsetOf(HttpHeaders headers) {
        Matcher m = CHARSET.matcher(headers.firstValue("Content-Type").orElse(""));
        if (m.find()) {
            try {
                return Charset.forName(m.group(1).toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return StandardCharsets.UTF_8;
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static String encode(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    @Override
    public void close() {
        client.close();
        executor.close();
    }
}
