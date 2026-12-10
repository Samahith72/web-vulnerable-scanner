package com.samahith.scanner.web;

import com.samahith.scanner.config.ScannerProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Identifies the client for rate limiting.
 *
 * <p>By default this is the TCP peer address. Behind a reverse proxy every request comes from
 * the proxy, so {@code scanner.rate-limit.client-ip-header} can name the header the proxy
 * sets; the right-most entry is used, because that is the one the nearest proxy appended
 * and a client cannot forge it. This value is used for rate limiting only, never for access
 * control (the demo site checks the real peer address).
 */
@Component
public class ClientIpResolver {

    private final String header;

    public ClientIpResolver(ScannerProperties properties) {
        this.header = properties.rateLimit().clientIpHeader();
    }

    public String resolve(HttpServletRequest request) {
        if (header != null && !header.isBlank()) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank()) {
                String[] parts = value.split(",");
                String last = parts[parts.length - 1].trim();
                if (!last.isEmpty() && last.length() <= 64) {
                    return last;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
