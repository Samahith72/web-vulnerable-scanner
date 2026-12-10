package com.samahith.scanner.scan;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.ScannerApplication;
import com.samahith.scanner.check.CrawlResult;
import com.samahith.scanner.check.Crawler;
import com.samahith.scanner.check.CsrfChecker;
import com.samahith.scanner.check.DvwaAuthenticator;
import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.HeaderChecker;
import com.samahith.scanner.check.JsLibraryChecker;
import com.samahith.scanner.check.JsVulnerabilityDatabase;
import com.samahith.scanner.check.XssChecker;
import com.samahith.scanner.config.ScannerProperties;
import com.samahith.scanner.http.HttpSettings;
import com.samahith.scanner.http.PolicyViolationException;
import com.samahith.scanner.http.ScanHttpClient;
import com.samahith.scanner.http.UrlPolicy;
import com.samahith.scanner.target.AuthType;
import com.samahith.scanner.target.ScanTarget;
import com.samahith.scanner.target.TargetRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Runs a scan of an allow-listed target: optional login, header check, crawl, then the
 * XSS, CSRF and JavaScript library checks. Every request goes through one
 * {@link ScanHttpClient}, so the login session is shared and the {@link UrlPolicy} applies
 * to all of them.
 */
@Service
public class ScanService {

    private static final Logger log = LoggerFactory.getLogger(ScanService.class);

    private final TargetRegistry targets;
    private final ScanStore store;
    private final ScanGuard guard;
    private final ScannerProperties properties;
    private final JsLibraryChecker jsChecker;

    public ScanService(TargetRegistry targets, ScanStore store, ScanGuard guard, ScannerProperties properties) {
        this.targets = targets;
        this.store = store;
        this.guard = guard;
        this.properties = properties;
        this.jsChecker = new JsLibraryChecker(JsVulnerabilityDatabase.loadDefault());
    }

    /**
     * Scans the named target on behalf of {@code clientId}.
     *
     * @throws ScanExceptions.UnknownTargetException if the name is not configured
     * @throws ScanExceptions.RateLimitedException   if the client is over its rate limit
     * @throws ScanExceptions.ScannerBusyException   if all scan slots are taken
     */
    public ScanReport scan(String targetName, String clientId) {
        ScanTarget target = targets.resolve(targetName).orElseThrow(ScanExceptions.UnknownTargetException::new);
        try (ScanGuard.Permit permit = guard.admit(clientId)) {
            ScanReport report = run(target);
            store.save(report);
            log.info("Scan {} of target '{}' finished: {} findings in {} ms",
                    report.id(), target.name(), report.findings().size(), report.durationMillis());
            return report;
        }
    }

    ScanReport run(ScanTarget target) {
        Instant started = Instant.now();
        List<Finding> findings = new ArrayList<>();
        UrlPolicy policy = UrlPolicy.forTarget(target.baseUri(), target.demo(), properties.allowPrivateNetworks());
        CrawlResult crawl = new CrawlResult(List.of(), List.of(), List.of());

        try (ScanHttpClient http = new ScanHttpClient(policy, HttpSettings.from(properties.http()))) {
            if (isAllowed(policy, target, findings)) {
                Crawler crawler = new Crawler(target.excludePaths());

                if (target.auth() == AuthType.DVWA) {
                    DvwaAuthenticator.Result login = new DvwaAuthenticator()
                            .login(http, target.baseUri(), target.username(), target.password());
                    if (!login.success()) {
                        findings.add(Finding.error("Authentication", target.baseUri().toString(), login.message(),
                                "Check the target's credentials in the scanner configuration."));
                    }
                }

                findings.addAll(new HeaderChecker().check(http, target.baseUri()));
                crawl = crawler.crawl(http, target.baseUri(), properties.maxPages());
                findings.addAll(XssChecker.withRandomMarker(crawler).check(http, crawl.forms()));
                findings.addAll(new CsrfChecker().check(crawl.forms()));
                findings.addAll(jsChecker.checkPages(crawl.pages()));

                if (http.deadlinePassed()) {
                    findings.add(Finding.error("Scan Time Limit", target.baseUri().toString(),
                            "The scan reached its time budget of " + properties.http().scanTimeout().toSeconds()
                                    + " seconds; results may be incomplete.",
                            "Scan a smaller part of the site, or raise scanner.http.scan-timeout."));
                }
            }
        }
        return ScanReport.of(UUID.randomUUID(), target.name(), target.baseUri().toString(), started, Instant.now(),
                crawl.visitedPages(), crawl.forms().size(), findings, ScannerApplication.VERSION);
    }

    private static boolean isAllowed(UrlPolicy policy, ScanTarget target, List<Finding> findings) {
        try {
            policy.check(target.baseUri());
            return true;
        } catch (PolicyViolationException e) {
            findings.add(Finding.error("Scan Policy", target.baseUri().toString(), e.getMessage(),
                    "Targets must resolve to public addresses. For local development only, set "
                            + "scanner.allow-private-networks=true."));
            return false;
        }
    }
}
