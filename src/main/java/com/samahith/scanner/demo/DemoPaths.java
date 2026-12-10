package com.samahith.scanner.demo;

import jakarta.servlet.http.HttpServletRequest;

/** Recognizes requests for the built-in demo site. */
public final class DemoPaths {

    private DemoPaths() {
    }

    /** True for /demo and everything under /demo/, using the container-normalized path. */
    public static boolean isDemo(HttpServletRequest request) {
        String path = request.getServletPath() + (request.getPathInfo() == null ? "" : request.getPathInfo());
        if (path.isEmpty()) {
            path = request.getRequestURI().substring(request.getContextPath().length());
        }
        return path.equals("/demo") || path.startsWith("/demo/");
    }
}
