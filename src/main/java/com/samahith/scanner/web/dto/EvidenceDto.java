package com.samahith.scanner.web.dto;

/**
 * Proof for a finding. Always null until the scan engine upgrade records it; defined now so
 * clients can be written against the final shape.
 *
 * @param request  the request that triggered the issue
 * @param response the relevant part of the response
 */
public record EvidenceDto(String request, String response) {
}
