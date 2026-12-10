package com.samahith.scanner.check;

import java.util.List;

/**
 * What the crawler found.
 *
 * @param visitedPages every URL fetched, in crawl order
 * @param pages        the HTML pages among them, with their content
 * @param forms        all forms on those pages
 */
public record CrawlResult(List<String> visitedPages, List<CrawledPage> pages, List<HtmlForm> forms) {

    public CrawlResult {
        visitedPages = List.copyOf(visitedPages);
        pages = List.copyOf(pages);
        forms = List.copyOf(forms);
    }

    /** A fetched HTML page. */
    public record CrawledPage(String url, String html) {
    }
}
