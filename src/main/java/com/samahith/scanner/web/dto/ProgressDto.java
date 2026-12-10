package com.samahith.scanner.web.dto;

/**
 * Live progress of a scan.
 *
 * @param phase         LOGIN, HEADERS, CRAWL, XSS, CSRF or JS; null while queued
 * @param pagesVisited  pages fetched by the crawler so far
 * @param findingsSoFar findings recorded so far
 */
public record ProgressDto(String phase, int pagesVisited, int findingsSoFar) {
}
