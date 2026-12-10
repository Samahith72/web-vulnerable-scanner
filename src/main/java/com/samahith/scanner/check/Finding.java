package com.samahith.scanner.check;

import java.util.Comparator;

/**
 * One result of a check. Every check returns findings in this shape.
 *
 * @param check          name of the check, e.g. "Reflected XSS"
 * @param severity       how serious it is
 * @param owasp          OWASP Top 10 (2021) category, or null
 * @param url            where it was found, or null
 * @param description    what was found and why it matters (may contain attacker-controlled text:
 *                       always escape when rendering)
 * @param recommendation how to fix it
 */
public record Finding(
        String check,
        Severity severity,
        String owasp,
        String url,
        String description,
        String recommendation) {

    /** High first, then Medium, Low, Error. */
    public static final Comparator<Finding> BY_SEVERITY = Comparator.comparing(Finding::severity);

    public static final String A01 = "A01:2021 Broken Access Control";
    public static final String A03 = "A03:2021 Injection";
    public static final String A05 = "A05:2021 Security Misconfiguration";
    public static final String A06 = "A06:2021 Vulnerable and Outdated Components";

    /** A check that could not run, e.g. because the target was unreachable. */
    public static Finding error(String check, String url, String description, String recommendation) {
        return new Finding(check, Severity.ERROR, null, url, description, recommendation);
    }
}
