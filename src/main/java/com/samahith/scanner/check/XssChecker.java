package com.samahith.scanner.check;

import java.io.IOException;
import java.net.URI;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.samahith.scanner.http.HttpResult;
import com.samahith.scanner.http.ScanHttpClient;

/**
 * Tests forms for reflected XSS: submits a marker payload in every text-like field and
 * flags the form if the payload comes back unescaped.
 * Maps to OWASP A03:2021 Injection.
 *
 * <p>The marker is random per scan, so a page that happens to contain a fixed test
 * string (or a cached earlier reflection) cannot produce a false positive.
 */
public class XssChecker {

    private static final Set<String> TEXT_TYPES = Set.of("text", "search", "email", "url", "textarea", "hidden", "tel");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String payload;
    private final Crawler skipRules;

    public XssChecker(String marker) {
        this(marker, new Crawler());
    }

    /**
     * @param marker    unique string to look for in responses
     * @param skipRules forms whose action matches its logout/exclude rules are not submitted
     */
    public XssChecker(String marker, Crawler skipRules) {
        if (!marker.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Marker must be alphanumeric");
        }
        this.payload = "<script>" + marker + "</script>";
        this.skipRules = skipRules;
    }

    /** A checker with a fresh random marker. */
    public static XssChecker withRandomMarker(Crawler skipRules) {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return new XssChecker("xss_" + HexFormat.of().formatHex(bytes), skipRules);
    }

    /** The exact string submitted; finding it verbatim in a response means it was not escaped. */
    public String payload() {
        return payload;
    }

    public List<Finding> check(ScanHttpClient http, List<HtmlForm> forms) {
        List<Finding> findings = new ArrayList<>();
        Set<String> tested = new HashSet<>();

        for (HtmlForm form : forms) {
            URI action = form.actionUri().orElse(null);
            if (action == null || !http.policy().inScope(action) || skipRules.isSkipped(action)) {
                continue;
            }
            // Never submit login or password-change forms: that could change or lock the
            // target's credentials (DVWA's CSRF page changes the admin password over GET).
            if (form.fields().stream().anyMatch(f -> "password".equals(f.type()))) {
                continue;
            }
            Map<String, String> data = buildFormData(form);
            if (data.isEmpty()) {
                continue;
            }
            String method = form.isPost() ? "POST" : "GET";
            if (!tested.add(method + " " + action + " " + data.keySet())) {
                continue; // same form repeated on several pages
            }
            HttpResult response;
            try {
                response = form.isPost() ? http.postForm(action, data) : http.get(action, data);
            } catch (IOException e) {
                continue;
            }
            if (response.body().contains(payload)) {
                findings.add(new Finding("Reflected XSS", Severity.HIGH, Finding.A03, action.toString(),
                        method + " form at " + action + " (found on " + form.page() + ") reflects unsanitized input. "
                                + "The payload '" + payload + "' was returned unescaped in the response.",
                        "Escape all user input for the context it is rendered in (HTML body, attribute, "
                                + "JavaScript, URL). Add a Content-Security-Policy as an additional layer of defense."));
            }
        }
        return findings;
    }

    private Map<String, String> buildFormData(HtmlForm form) {
        Map<String, String> data = new LinkedHashMap<>();
        for (FormField field : form.fields()) {
            if (field.name() == null || field.name().isEmpty()) {
                continue;
            }
            String type = field.type() == null ? "text" : field.type();
            if (CsrfChecker.isCsrfTokenField(field) && !field.value().isEmpty()) {
                data.put(field.name(), field.value()); // keep anti-CSRF tokens intact
            } else if (TEXT_TYPES.contains(type)) {
                data.put(field.name(), payload);
            } else {
                // Checkboxes, submit buttons, selects: keep the page's value, or a safe default.
                data.put(field.name(), field.value().isEmpty() ? "1" : field.value());
            }
        }
        return data;
    }
}
