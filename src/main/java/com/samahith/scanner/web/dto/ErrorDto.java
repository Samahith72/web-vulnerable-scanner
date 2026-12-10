package com.samahith.scanner.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Error body of every API error response.
 *
 * @param retryAfterSeconds set for 429 and 503, same as the Retry-After header
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorDto(String error, Long retryAfterSeconds) {

    public static ErrorDto of(String error) {
        return new ErrorDto(error, null);
    }
}
