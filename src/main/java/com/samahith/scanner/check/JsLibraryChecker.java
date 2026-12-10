package com.samahith.scanner.check;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.samahith.scanner.http.HttpResult;
import com.samahith.scanner.http.ScanHttpClient;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/**
 * Finds known-vulnerable JavaScript libraries from the versions in {@code <script src>} URLs.
 * Maps to OWASP A06:2021 Vulnerable and Outdated Components.
 */
public class JsLibraryChecker {

    /** "jquery-1.12.4.min.js", "bootstrap.bundle-4.3.1.js". */
    private static final Pattern FILE_VERSION = Pattern.compile(
            "^(.*?)[-.](\\d+\\.\\d+(?:\\.\\d+)?)(?:\\.min)?\\.js$", Pattern.CASE_INSENSITIVE);
    /** CDN paths: ".../jquery/1.12.4/jquery.min.js", ".../jquery@3.4.1/dist/jquery.min.js". */
    private static final Pattern PATH_VERSION = Pattern.compile(
            "/([A-Za-z][\\w.-]*?)(?:/|@)v?(\\d+\\.\\d+(?:\\.\\d+)?)/", Pattern.CASE_INSENSITIVE);

    /** A versioned script found on a page. */
    public record DetectedScript(String name, String version, String src, String page) {
    }

    private final JsVulnerabilityDatabase database;

    public JsLibraryChecker(JsVulnerabilityDatabase database) {
        this.database = database;
    }

    /** Extracts script tags whose URL names a version; src is resolved against the page URL. */
    public static List<DetectedScript> extractScripts(String html, String pageUrl) {
        List<DetectedScript> scripts = new ArrayList<>();
        for (Element tag : Jsoup.parse(html, pageUrl).select("script[src]")) {
            String src = tag.attr("src");
            String fullSrc = tag.absUrl("src").isEmpty() ? src : tag.absUrl("src");
            String path = src.split("[?#]", 2)[0];
            String filename = path.substring(path.lastIndexOf('/') + 1);

            Matcher file = FILE_VERSION.matcher(filename);
            if (file.find()) {
                scripts.add(new DetectedScript(file.group(1).toLowerCase(Locale.ROOT), file.group(2), fullSrc, pageUrl));
                continue;
            }
            Matcher cdn = PATH_VERSION.matcher(path);
            if (cdn.find()) {
                scripts.add(new DetectedScript(cdn.group(1).toLowerCase(Locale.ROOT), cdn.group(2), fullSrc, pageUrl));
            }
        }
        return scripts;
    }

    /** Fetches each page and checks its scripts. */
    public List<Finding> check(ScanHttpClient http, List<String> pageUrls) {
        List<CrawlResult.CrawledPage> pages = new ArrayList<>();
        for (String url : pageUrls) {
            try {
                HttpResult response = http.get(URI.create(url));
                pages.add(new CrawlResult.CrawledPage(response.uri().toString(), response.body()));
            } catch (IOException | IllegalArgumentException e) {
                // unreachable page: nothing to check
            }
        }
        return checkPages(pages);
    }

    /** Checks pages the crawler already fetched; each library version is reported once. */
    public List<Finding> checkPages(List<CrawlResult.CrawledPage> pages) {
        List<Finding> findings = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (CrawlResult.CrawledPage page : pages) {
            for (DetectedScript script : extractScripts(page.html(), page.url())) {
                database.lookup(script.name())
                        .filter(lib -> lib.covers(script.version()))
                        .filter(lib -> seen.add(lib.name() + "@" + script.version()))
                        .ifPresent(lib -> findings.addAll(findingsFor(lib, script)));
            }
        }
        return findings;
    }

    private List<Finding> findingsFor(JsVulnerabilityDatabase.Library lib, DetectedScript script) {
        List<Finding> findings = new ArrayList<>();
        List<JsVulnerabilityDatabase.Advisory> advisories = database.advisoriesFor(lib, script.version());
        if (!advisories.isEmpty()) {
            String cves = advisories.stream()
                    .map(a -> a.id() + " (" + a.summary() + ")")
                    .distinct()
                    .collect(Collectors.joining("; "));
            findings.add(new Finding("Outdated JS Library", Severity.HIGH, Finding.A06, script.src(),
                    "Detected " + lib.name() + " v" + script.version() + " which has known vulnerabilities: "
                            + cves + ". Found on: " + script.page(),
                    "Upgrade " + lib.name() + " to the latest stable version. See https://nvd.nist.gov/ for CVE details."));
        }
        if (lib.endOfLife() != null) {
            findings.add(new Finding("End-of-life JS Library", Severity.MEDIUM, Finding.A06, script.src(),
                    "Detected " + lib.name() + " v" + script.version() + ". " + lib.endOfLife().message()
                            + " Found on: " + script.page(),
                    "Migrate off " + lib.name() + " to a maintained framework, or use a commercially supported "
                            + "long-term-support build."));
        }
        return findings;
    }
}
