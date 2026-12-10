package com.samahith.scanner.web.dto;

/** Number of findings per severity. */
public record SeverityCountsDto(int high, int medium, int low, int error) {

    public int total() {
        return high + medium + low + error;
    }
}
