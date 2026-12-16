package com.samahith.scanner.scan;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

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
import com.samahith.scanner.http.ScanAddressGuard;
import com.samahith.scanner.http.ScanHttpClient;
import com.samahith.scanner.http.UrlPolicy;
import com.samahith.scanner.target.AuthType;
import com.samahith.scanner.target.ScanTarget;
import com.samahith.scanner.target.TargetRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Accepts scans and runs them in the background on virtual threads.
 *
 * <p>A scan is QUEUED until {@link ScanGuard} gives it a running slot, then RUNNING through
 * the phases LOGIN (auth targets only), HEADERS, CRAWL, XSS, CSRF and JS, publishing
 * progress into its {@link ScanRun}. Every request goes through one {@link ScanHttpClient},
 * so the login session is shared and the {@link UrlPolicy} applies to all of them.
 */
@Service
public class ScanService {

    private static final Logger log = LoggerFactory.getLogger(ScanService.class);

    private final TargetRegistry targets;
    private final ScanStore store;
    private final ScanGuard guard;
    private final ScannerProperties properties;
    private final JsLibraryChecker jsChecker;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Clock clock = Clock.systemUTC();

    public ScanService(TargetRegistry targets, ScanStore store, ScanGuard guard, ScannerProperties properties) {
        // Scanning without the connect-time address check would reopen DNS rebinding.
        ScanAddressGuard.requireProvider();
        this.targets = targets;
        this.store = store;
        this.guard = guard;
        this.properties = properties;
        this.jsChecker = new JsLibraryChecker(JsVulnerabilityDatabase.loadDefault());
    }

    /**
     * Accepts a scan of the named target and starts it in the background.
     *
     * @return the new scan, in status QUEUED
     * @throws ScanExceptions.UnknownTargetException       if the name is not configured
     * @throws ScanExceptions.ProfileUnavailableException  if the profile is unknown or not available
     * @throws ScanExceptions.RateLimitedException         if the client is over its rate limit
     * @throws ScanExceptions.ScannerBusyException         if too many scans are running or queued
     */
    public ScanSnapshot submit(String targetName, String profileName, String clientId) {
        ScanTarget target = targets.resolve(targetName).orElseThrow(ScanExceptions.UnknownTargetException::new);
        ScanProfile profile = ScanProfile.parse(profileName).orElseThrow(() ->
                new ScanExceptions.ProfileUnavailableException("Unknown profile. Use QUICK."));
        if (!profile.available()) {
            throw new ScanExceptions.ProfileUnavailableException(
                    "The " + profile + " profile is not available yet. Use QUICK.");
        }
        ScanGuard.Permit permit = guard.admit(clientId);
        ScanRun run = new ScanRun(UUID.randomUUID(), target.name(), target.baseUri().toString(), target.demo(), profile,
                ScanPhase.planFor(target.auth() != AuthType.NONE), clock);
        store.save(run);
        // Taken before the scan is handed over: a fast scan may already have moved on by the
        // time the caller reads it, and the caller reports what was accepted.
        ScanSnapshot accepted = run.snapshot();
        try {
            executor.execute(() -> execute(run, target, permit));
        } catch (RejectedExecutionException e) {
            permit.close();
            run.fail("The scanner is shutting down.");
            return run.snapshot();
        }
        return accepted;
    }

    private void execute(ScanRun run, ScanTarget target, ScanGuard.Permit permit) {
        try (permit; ScanGuard.Permit slot = guard.awaitRunSlot()) {
            run.markRunning();
            runChecks(run, target);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            run.fail("The scan was interrupted.");
        } catch (RuntimeException e) {
            log.error("Scan {} of target '{}' failed", run.id(), target.name(), e);
            run.fail("The scan failed unexpectedly.");
        }
        ScanSnapshot done = run.snapshot();
        log.info("Scan {} of target '{}' ended {}: {} findings in {} ms", done.id(), target.name(), done.status(),
                done.findings().size(), done.durationMillis());
    }

    private void runChecks(ScanRun run, ScanTarget target) {
        UrlPolicy policy = UrlPolicy.forTarget(target.baseUri(), target.demo(), properties.allowPrivateNetworks());
        try (ScanHttpClient http = new ScanHttpClient(policy, HttpSettings.from(properties.http()))) {
            try {
                policy.check(target.baseUri());
            } catch (PolicyViolationException e) {
                run.addFindings(List.of(Finding.error("Scan Policy", target.baseUri().toString(), e.getMessage(),
                        "Targets must resolve to public addresses. For local development only, set "
                                + "scanner.allow-private-networks=true.")));
                run.fail("The target is blocked by the scan policy.");
                return;
            }
            Crawler crawler = new Crawler(target.excludePaths());

            if (target.auth() == AuthType.DVWA) {
                run.enterPhase(ScanPhase.LOGIN);
                DvwaAuthenticator.Result login = new DvwaAuthenticator()
                        .login(http, target.baseUri(), target.username(), target.password());
                if (!login.success()) {
                    run.addFindings(List.of(Finding.error("Authentication", target.baseUri().toString(),
                            login.message(), "Check the target's credentials in the scanner configuration.")));
                }
            }

            run.enterPhase(ScanPhase.HEADERS);
            run.addFindings(new HeaderChecker().check(http, target.baseUri()));

            run.enterPhase(ScanPhase.CRAWL);
            CrawlResult crawl = crawler.crawl(http, target.baseUri(), properties.maxPages(), run::pageVisited);
            run.formsFound(crawl.forms().size());

            run.enterPhase(ScanPhase.XSS);
            run.addFindings(XssChecker.withRandomMarker(crawler).check(http, crawl.forms()));

            run.enterPhase(ScanPhase.CSRF);
            run.addFindings(new CsrfChecker().check(crawl.forms()));

            run.enterPhase(ScanPhase.JS);
            run.addFindings(jsChecker.checkPages(crawl.pages()));

            if (http.deadlinePassed()) {
                run.addFindings(List.of(Finding.error("Scan Time Limit", target.baseUri().toString(),
                        "The scan reached its time budget of " + properties.http().scanTimeout().toSeconds()
                                + " seconds; results may be incomplete.",
                        "Scan a smaller part of the site, or raise scanner.http.scan-timeout.")));
                run.finish(ScanStatus.TIMED_OUT);
            } else {
                run.finish(ScanStatus.COMPLETED);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
