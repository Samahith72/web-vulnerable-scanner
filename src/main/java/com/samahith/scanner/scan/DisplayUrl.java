package com.samahith.scanner.scan;

import java.net.URI;

/**
 * Shortens URLs for display. Demo-target URLs point at the scanner's own loopback address
 * and port (http://127.0.0.1:8080/demo/search), which means nothing to a visitor, so they are
 * shown relative to the target's origin (/demo/search). Other targets keep the full URL.
 */
public final class DisplayUrl {

    private DisplayUrl() {
    }

    /**
     * @param url       the URL as found; may contain reflected payloads, so it is handled as a
     *                  string, never parsed
     * @param targetUrl the scan's target URL
     * @param demo      whether the target is the built-in demo site
     * @return the URL to display; {@code url} itself unless it is a demo URL on the target's origin
     */
    public static String of(String url, String targetUrl, boolean demo) {
        if (!demo || url == null || targetUrl == null) {
            return url;
        }
        String origin = originOf(targetUrl);
        if (origin == null || !url.startsWith(origin)) {
            return url;
        }
        String rest = url.substring(origin.length());
        if (rest.isEmpty()) {
            return "/";
        }
        return rest.startsWith("/") ? rest : url; // "http://host:80evil" is not on the origin
    }

    private static String originOf(String targetUrl) {
        try {
            URI target = URI.create(targetUrl);
            if (target.getScheme() == null || target.getRawAuthority() == null) {
                return null;
            }
            return target.getScheme() + "://" + target.getRawAuthority();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
