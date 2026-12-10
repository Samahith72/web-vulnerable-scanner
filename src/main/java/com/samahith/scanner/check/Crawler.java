package com.samahith.scanner.check;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.samahith.scanner.http.HttpResult;
import com.samahith.scanner.http.ScanHttpClient;
import com.samahith.scanner.http.UrlPolicy;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Crawls the target breadth-first, collecting pages and forms for the other checks.
 *
 * <p>Uses the scan's {@link ScanHttpClient}, so an authenticated session carries over.
 * Stays inside the target's origin and path prefix, never follows logout links or
 * excluded paths, and stops after {@code maxPages} pages.
 */
public class Crawler {

    private static final Pattern LOGOUT = Pattern.compile("log-?out|log-?off|sign-?out|sign-?off",
            Pattern.CASE_INSENSITIVE);

    private final List<String> excludePaths;

    public Crawler() {
        this(List.of());
    }

    /** @param excludePaths path substrings that are never requested */
    public Crawler(List<String> excludePaths) {
        this.excludePaths = excludePaths.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(p -> p.toLowerCase(Locale.ROOT))
                .toList();
    }

    public CrawlResult crawl(ScanHttpClient http, URI start, int maxPages) {
        return crawl(http, start, maxPages, url -> { });
    }

    /**
     * @param onPageVisited called with each URL as soon as it has been fetched, for progress reporting
     */
    public CrawlResult crawl(ScanHttpClient http, URI start, int maxPages,
                             java.util.function.Consumer<String> onPageVisited) {
        UrlPolicy policy = http.policy();
        Set<String> visited = new LinkedHashSet<>();
        Set<String> queued = new LinkedHashSet<>();
        Deque<URI> toVisit = new ArrayDeque<>();
        List<CrawlResult.CrawledPage> pages = new ArrayList<>();
        List<HtmlForm> forms = new ArrayList<>();

        URI first = stripFragment(start);
        toVisit.add(first);
        queued.add(first.toString());
        int attempts = 0;

        while (!toVisit.isEmpty() && visited.size() < maxPages && attempts < maxPages * 3 && !http.deadlinePassed()) {
            URI url = toVisit.poll();
            attempts++;
            HttpResult response;
            try {
                response = http.get(url);
            } catch (IOException e) {
                continue; // skip pages that fail to load or are blocked by the policy
            }
            visited.add(url.toString());
            onPageVisited.accept(url.toString());
            if (!response.isHtml()) {
                continue;
            }
            // Relative links and form actions resolve against the URL actually served.
            String pageUrl = response.uri().toString();
            Document doc = Jsoup.parse(response.body(), pageUrl);
            pages.add(new CrawlResult.CrawledPage(pageUrl, response.body()));
            forms.addAll(extractForms(doc, pageUrl));

            for (Element link : doc.select("a[href]")) {
                URI next = toUri(link.absUrl("href"));
                if (next == null || !policy.inScope(next) || isSkipped(next)) {
                    continue;
                }
                if (queued.add(next.toString())) {
                    toVisit.add(next);
                }
            }
        }
        return new CrawlResult(new ArrayList<>(visited), pages, forms);
    }

    /** True for logout links and excluded paths, which must never be requested. */
    public boolean isSkipped(URI uri) {
        String pathAndQuery = (uri.getRawPath() == null ? "" : uri.getRawPath())
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        if (LOGOUT.matcher(pathAndQuery).find()) {
            return true;
        }
        String lower = pathAndQuery.toLowerCase(Locale.ROOT);
        return excludePaths.stream().anyMatch(lower::contains);
    }

    /** True if {@code link}, resolved against {@code base}, is inside the target's scope. */
    public static boolean isInternalLink(String base, String link) {
        try {
            URI baseUri = URI.create(base);
            return new UrlPolicy(baseUri, false, true, host -> new java.net.InetAddress[0])
                    .inScope(baseUri.resolve(link));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Extracts every form on a page with its input fields. */
    public static List<HtmlForm> extractForms(Document doc, String pageUrl) {
        List<HtmlForm> forms = new ArrayList<>();
        for (Element form : doc.select("form")) {
            List<FormField> fields = new ArrayList<>();
            for (Element input : form.select("input, textarea, select")) {
                String name = input.hasAttr("name") ? input.attr("name") : null;
                String type = switch (input.tagName()) {
                    case "textarea" -> "textarea";
                    case "select" -> "select";
                    default -> input.hasAttr("type") ? input.attr("type").toLowerCase(Locale.ROOT) : "text";
                };
                fields.add(new FormField(name, type, input.attr("value")));
            }
            String method = form.hasAttr("method") ? form.attr("method").toLowerCase(Locale.ROOT) : "get";
            forms.add(new HtmlForm(pageUrl, form.attr("action"), method, fields));
        }
        return forms;
    }

    private static URI toUri(String absolute) {
        if (absolute == null || absolute.isEmpty()) {
            return null;
        }
        try {
            return stripFragment(URI.create(absolute));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static URI stripFragment(URI uri) {
        if (uri.getRawFragment() == null) {
            return uri;
        }
        String s = uri.toString();
        return URI.create(s.substring(0, s.indexOf('#')));
    }
}
