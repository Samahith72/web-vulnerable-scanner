package com.samahith.scanner.web;

import com.samahith.scanner.config.ScannerProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Identifies the client for rate limiting.
 *
 * <p>By default this is the TCP peer address. Behind reverse proxies every request comes from
 * the nearest proxy, so {@code scanner.rate-limit.client-ip-header} can name the header the
 * proxies append to (normally {@code X-Forwarded-For}), and
 * {@code scanner.rate-limit.trusted-proxy-hops} says how many proxies append to it. Each proxy
 * adds the address it received the request from, so counting that many entries from the
 * right gives the address the outermost trusted proxy saw; entries further left were sent by
 * the client and can be forged. With one proxy (Render) that is the right-most entry.
 *
 * <p>Only set the header when the app is reachable solely through those proxies: otherwise a
 * client could send its own header. This value is used for rate limiting only, never for
 * access control (the demo site checks the real peer address).
 */
@Component
public class ClientIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ClientIpResolver.class);
    private static final int MAX_LENGTH = 64;

    private final String header;
    private final int trustedProxyHops;

    @Autowired
    public ClientIpResolver(ScannerProperties properties) {
        this(properties.rateLimit().clientIpHeader(), properties.rateLimit().trustedProxyHops());
    }

    ClientIpResolver(String header, int trustedProxyHops) {
        if (trustedProxyHops < 1) {
            throw new IllegalArgumentException("scanner.rate-limit.trusted-proxy-hops must be at least 1");
        }
        this.header = header == null ? "" : header.trim();
        this.trustedProxyHops = trustedProxyHops;
    }

    public String resolve(HttpServletRequest request) {
        String client = fromHeader(request);
        String resolved = client != null ? client : request.getRemoteAddr();
        log.debug("Client IP for rate limiting: {} (peer {}, {} {})", resolved, request.getRemoteAddr(),
                header.isEmpty() ? "no proxy header" : header, header.isEmpty() ? "" : request.getHeader(header));
        return resolved;
    }

    private String fromHeader(HttpServletRequest request) {
        if (header.isEmpty()) {
            return null;
        }
        String value = request.getHeader(header);
        if (value == null || value.isBlank()) {
            return null;
        }
        String[] entries = value.split(",");
        if (entries.length < trustedProxyHops) {
            // Fewer entries than trusted proxies: the request did not come through all of them.
            return null;
        }
        String entry = entries[entries.length - trustedProxyHops].trim();
        return entry.isEmpty() || entry.length() > MAX_LENGTH ? null : entry;
    }
}
