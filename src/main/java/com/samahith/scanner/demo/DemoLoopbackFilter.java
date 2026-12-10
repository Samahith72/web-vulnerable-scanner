package com.samahith.scanner.demo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DemoLoopbackFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isLoopback(request.getRemoteAddr())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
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
