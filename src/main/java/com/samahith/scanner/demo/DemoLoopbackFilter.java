package com.samahith.scanner.demo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Serves the deliberately vulnerable demo site only to loopback clients, i.e. to the
 * scanner itself. Everyone else gets a 404.
 *
 * <p>The check uses {@link HttpServletRequest#getRemoteAddr()}, the TCP peer. This is only
 * sound with {@code server.forward-headers-strategy=none}; otherwise a client could claim
 * to be 127.0.0.1 with an X-Forwarded-For header.
 *
 * <p>{@code scanner.demo-latency} (default 0, at most 2s) delays each demo response so a scan
 * of the demo takes long enough to watch its progress; the end-to-end tests and screenshots
 * use it. It never affects real targets.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DemoLoopbackFilter extends OncePerRequestFilter {

    static final Duration MAX_LATENCY = Duration.ofSeconds(2);

    private final Duration latency;

    public DemoLoopbackFilter(@Value("${scanner.demo-latency:0ms}") Duration latency) {
        this.latency = latency.isNegative() ? Duration.ZERO
                : latency.compareTo(MAX_LATENCY) > 0 ? MAX_LATENCY : latency;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isLoopback(request.getRemoteAddr())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (!latency.isZero()) {
            try {
                Thread.sleep(latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !DemoPaths.isDemo(request);
    }

    static boolean isLoopback(String remoteAddr) {
        // Accept only IP literals (IPv4 dotted, or IPv6 which always contains ':') so that
        // getByName never performs a DNS lookup.
        boolean ipLiteral = remoteAddr != null
                && (remoteAddr.matches("[0-9.]{7,15}") || remoteAddr.contains(":") && remoteAddr.matches("[0-9A-Za-z.:%\\[\\]]+"));
        if (!ipLiteral) {
            return false;
        }
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
