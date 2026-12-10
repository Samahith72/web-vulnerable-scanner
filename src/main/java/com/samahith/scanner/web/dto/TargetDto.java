package com.samahith.scanner.web.dto;

/**
 * A scan target as clients see it. URLs and credentials of configured targets are never
 * exposed.
 *
 * @param demo true for the built-in demo site
 */
public record TargetDto(String name, String description, boolean demo) {
}
