package com.samahith.scanner.web.dto;

/**
 * An OWASP Top 10 (2021) category.
 *
 * @param id   e.g. "A03:2021"
 * @param name e.g. "Injection"
 * @param url  the category's page on owasp.org
 */
public record OwaspDto(String id, String name, String url) {
}
