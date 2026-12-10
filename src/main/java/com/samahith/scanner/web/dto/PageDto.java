package com.samahith.scanner.web.dto;

import java.util.List;

/**
 * A page of results.
 *
 * @param page       0-based page number
 * @param totalItems items across all pages
 */
public record PageDto<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public static <T> PageDto<T> of(List<T> all, int page, int size) {
        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        int totalPages = all.isEmpty() ? 0 : (all.size() + size - 1) / size;
        return new PageDto<>(List.copyOf(all.subList(from, to)), page, size, all.size(), totalPages);
    }
}
