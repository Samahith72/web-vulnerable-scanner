package com.samahith.scanner.web.dto;

/** Number of findings in one OWASP category. */
public record OwaspCountDto(String id, String name, int count) {
}
