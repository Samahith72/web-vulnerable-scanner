package com.samahith.scanner.web.dto;

/**
 * One finding.
 *
 * @param id             stable within a scan (discovery order); use it to link to the finding
 * @param severity       "High", "Medium", "Low" or "Error"
 * @param owasp          the OWASP category, or null for findings without one (errors)
 * @param cwe            CWE id such as "CWE-79"; null until the scan engine upgrade
 * @param url            affected URL. Text from the scanned site: display it, never link to it
 * @param description    may contain text reflected by the target; render as text only
 * @param evidence       null until the scan engine upgrade
 */
public record FindingDto(
        int id,
        String check,
        String severity,
        OwaspDto owasp,
        String cwe,
        String url,
        String description,
        String recommendation,
        EvidenceDto evidence) {
}
