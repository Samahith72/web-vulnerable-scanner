package com.samahith.scanner.check;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Flags POST forms without a CSRF token field.
 * Maps to OWASP A01:2021 Broken Access Control.
 */
public class CsrfChecker {

    /** Common names of CSRF token fields across frameworks. */
    public static final Set<String> CSRF_TOKEN_NAMES = Set.of(
            "csrf_token",
            "csrftoken",
            "csrf",
            "_csrf",
            "_token",
            "user_token",
            "authenticity_token",
            "requestverificationtoken",
            "__requestverificationtoken",
            "x-csrf-token");

    /** True if this field looks like a CSRF token: a known name, or a hidden field named like one. */
    public static boolean isCsrfTokenField(FormField field) {
        String name = field.name() == null ? "" : field.name().toLowerCase(Locale.ROOT);
        String type = field.type() == null ? "" : field.type().toLowerCase(Locale.ROOT);
        if (CSRF_TOKEN_NAMES.contains(name)) {
            return true;
        }
        return type.equals("hidden") && (name.contains("csrf") || name.contains("token"));
    }

    public static boolean hasCsrfToken(List<FormField> fields) {
        return fields.stream().anyMatch(CsrfChecker::isCsrfTokenField);
    }

    /**
     * Checks every POST form. GET forms are skipped: GET must not change server state,
     * so it is not expected to carry a token.
     */
    public List<Finding> check(List<HtmlForm> forms) {
        List<Finding> findings = new ArrayList<>();
        Set<HtmlForm> seen = new HashSet<>();
        for (HtmlForm form : forms) {
            if (!form.isPost() || hasCsrfToken(form.fields()) || !seen.add(form)) {
                continue;
            }
            String url = form.actionUri().map(Object::toString).orElse(form.page());
            findings.add(new Finding("Missing CSRF Token", Severity.HIGH, Finding.A01, url,
                    "POST form on " + form.page() + " (action: '" + form.action() + "') has no CSRF token field. "
                            + "An attacker could trick an authenticated user into submitting this form "
                            + "from a malicious site.",
                    "Add a unique, unpredictable CSRF token to every POST form and validate it server-side "
                            + "on every state-changing request. Use the SameSite cookie attribute as an "
                            + "additional layer of defense."));
        }
        return findings;
    }
}
