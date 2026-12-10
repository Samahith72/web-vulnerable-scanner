package com.samahith.scanner.scan;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.Severity;

/** Builds scan runs in a given state for tests. */
public final class ScanRunFixtures {

    public static final String XSS_PAYLOAD = "<script>xss_feedfacecafebeef</script>";

    private ScanRunFixtures() {
    }

    public static ScanRun queued(String target) {
        return new ScanRun(UUID.randomUUID(), target, "http://test.com/", ScanProfile.QUICK, ScanPhase.planFor(false),
                Clock.systemUTC());
    }

    public static ScanRun running(String target, ScanPhase phase, List<Finding> findingsSoFar) {
        ScanRun run = queued(target);
        run.markRunning();
        run.enterPhase(phase);
        run.pageVisited("http://test.com/");
        run.addFindings(findingsSoFar);
        return run;
    }

    public static ScanRun completed(String target, List<Finding> findings) {
        ScanRun run = running(target, ScanPhase.JS, findings);
        run.formsFound(2);
        run.finish(ScanStatus.COMPLETED);
        return run;
    }

    /** Low, High (with a reflected payload), Medium, Error: deliberately not in severity order. */
    public static List<Finding> mixedFindings() {
        return List.of(
                new Finding("Missing Header: Referrer-Policy", Severity.LOW, Finding.A05, "http://test.com/",
                        "Referrer leaks", "Add Referrer-Policy"),
                new Finding("Reflected XSS", Severity.HIGH, Finding.A03, "http://test.com/search?q=x",
                        "The payload '" + XSS_PAYLOAD + "' was returned unescaped.", "Escape output"),
                new Finding("Missing CSRF Token", Severity.MEDIUM, Finding.A01, "http://test.com/contact",
                        "POST form without token", "Add a token"),
                Finding.error("Header Check", "http://test.com/", "Timed out", "Retry"));
    }
}
