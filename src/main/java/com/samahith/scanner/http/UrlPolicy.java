package com.samahith.scanner.http;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides which URLs one scan may request.
 *
 * <p>A URL is allowed only when it is
 * <ol>
 *   <li>http or https, without user-info;</li>
 *   <li>on the same scheme, host and port as the target (its "origin");</li>
 *   <li>inside the target's path prefix (the directory of the start URL);</li>
 *   <li>not resolving to a private, loopback, link-local (including the cloud metadata
 *       address 169.254.169.254) or otherwise non-public address. The built-in demo
 *       target is the only exception: it may use loopback.</li>
 * </ol>
 * Every request, every redirect hop and every crawled link goes through {@link #check(URI)}.
 */
public final class UrlPolicy {

    /** Resolves host names; swappable so tests can avoid real DNS. */
    @FunctionalInterface
    public interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final URI base;
    private final String scheme;
    private final String host;
    private final int port;
    private final String pathPrefix;
    private final boolean allowLoopback;
    private final boolean allowPrivate;
    private final HostResolver resolver;
    private final Map<String, InetAddress[]> resolved = new ConcurrentHashMap<>();

    /**
     * @param base         the target's start URL
     * @param demoTarget   true for the built-in demo site, which may be on loopback
     * @param allowPrivate allow any non-public address (local development only)
     * @param resolver     DNS resolver
     */
    public UrlPolicy(URI base, boolean demoTarget, boolean allowPrivate, HostResolver resolver) {
        if (base.getHost() == null) {
            throw new IllegalArgumentException("Target URL has no host: " + base);
        }
        this.base = base;
        this.scheme = base.getScheme().toLowerCase(Locale.ROOT);
        this.host = base.getHost().toLowerCase(Locale.ROOT);
        this.port = effectivePort(base);
        this.pathPrefix = directoryOf(base.getRawPath());
        this.allowLoopback = demoTarget;
        this.allowPrivate = allowPrivate;
        this.resolver = resolver;
    }

    /** A policy that resolves with the system DNS. */
    public static UrlPolicy forTarget(URI base, boolean demoTarget, boolean allowPrivate) {
        return new UrlPolicy(base, demoTarget, allowPrivate, InetAddress::getAllByName);
    }

    public URI base() {
        return base;
    }

    public String pathPrefix() {
        return pathPrefix;
    }

    /**
     * Cheap scope test (no DNS): same origin and inside the path prefix.
     */
    public boolean inScope(URI uri) {
        return scopeViolation(uri) == null;
    }

    /**
     * Full check: scope plus address. Throws when the URL must not be requested.
     */
    public void check(URI uri) throws PolicyViolationException {
        String violation = scopeViolation(uri);
        if (violation != null) {
            throw new PolicyViolationException(uri, violation);
        }
        InetAddress[] addresses;
        try {
            addresses = resolved.computeIfAbsent(uri.getHost().toLowerCase(Locale.ROOT), h -> {
                try {
                    return resolver.resolve(h);
                } catch (UnknownHostException e) {
                    return new InetAddress[0];
                }
            });
        } catch (RuntimeException e) {
            addresses = new InetAddress[0];
        }
        if (addresses.length == 0) {
            throw new PolicyViolationException(uri, "host does not resolve");
        }
        for (InetAddress address : addresses) {
            if (!permits(address)) {
                throw new PolicyViolationException(uri, "address " + address.getHostAddress() + " is not public");
            }
        }
    }

    /**
     * Whether this target may connect to {@code address}. Also enforced at connect time by
     * {@link ScanAddressGuard}, so a second DNS answer cannot differ from the checked one.
     */
    public boolean permits(InetAddress address) {
        return !isRestricted(address) || allowPrivate || allowLoopback && address.isLoopbackAddress();
    }

    private String scopeViolation(URI uri) {
        if (uri == null || !uri.isAbsolute() || uri.isOpaque()) {
            return "not an absolute http(s) URL";
        }
        String s = uri.getScheme().toLowerCase(Locale.ROOT);
        if (!s.equals("http") && !s.equals("https")) {
            return "scheme " + s + " is not allowed";
        }
        if (uri.getRawUserInfo() != null) {
            return "user-info in URLs is not allowed";
        }
        if (uri.getHost() == null) {
            return "no host";
        }
        if (!s.equals(scheme) || !uri.getHost().toLowerCase(Locale.ROOT).equals(host) || effectivePort(uri) != port) {
            return "outside the target origin";
        }
        String rawPath = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        String lower = rawPath.toLowerCase(Locale.ROOT);
        // Encoded dots or slashes could escape the prefix after the server decodes them.
        if (lower.contains("%2e") || lower.contains("%2f") || lower.contains("%5c") || rawPath.contains("\\")) {
            return "encoded path separators are not allowed";
        }
        String normalized = URI.create("http://x" + rawPath).normalize().getRawPath();
        boolean insidePrefix = normalized.startsWith(pathPrefix) || (normalized + "/").equals(pathPrefix);
        if (normalized.startsWith("/..") || !insidePrefix) {
            return "outside the target path " + pathPrefix;
        }
        return null;
    }

    /** True for any address that is not a normal public unicast address. */
    public static boolean isRestricted(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            return isRestrictedV4(b);
        }
        if (address instanceof Inet6Address) {
            int first = b[0] & 0xFF;
            if ((first & 0xFE) == 0xFC) {
                return true; // fc00::/7 unique local
            }
            boolean nat64 = (b[0] & 0xFF) == 0x00 && (b[1] & 0xFF) == 0x64 && (b[2] & 0xFF) == 0xFF && (b[3] & 0xFF) == 0x9B;
            for (int i = 4; i < 12 && nat64; i++) {
                nat64 = b[i] == 0;
            }
            if (nat64) {
                return isRestrictedV4(new byte[] {b[12], b[13], b[14], b[15]}); // 64:ff9b::/96
            }
            boolean ipv4Compatible = true;
            for (int i = 0; i < 12; i++) {
                ipv4Compatible &= b[i] == 0;
            }
            return ipv4Compatible; // ::a.b.c.d (deprecated) and ::
        }
        return true;
    }

    private static boolean isRestrictedV4(byte[] b) {
        int a0 = b[0] & 0xFF;
        int a1 = b[1] & 0xFF;
        int a2 = b[2] & 0xFF;
        return a0 == 0                                   // 0.0.0.0/8
                || a0 == 10                              // 10/8
                || a0 == 127                             // loopback
                || a0 == 169 && a1 == 254                // link-local incl. 169.254.169.254 metadata
                || a0 == 172 && a1 >= 16 && a1 <= 31     // 172.16/12
                || a0 == 192 && a1 == 168                // 192.168/16
                || a0 == 100 && a1 >= 64 && a1 <= 127    // 100.64/10 carrier-grade NAT
                || a0 == 192 && a1 == 0 && a2 == 0       // 192.0.0/24 IETF protocol assignments
                || a0 == 198 && (a1 == 18 || a1 == 19)   // 198.18/15 benchmarking
                || a0 >= 224;                            // multicast, reserved, broadcast
    }

    static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    /** "/a/b/page.php" becomes "/a/b/"; "" becomes "/". */
    static String directoryOf(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) {
            return "/";
        }
        return rawPath.substring(0, rawPath.lastIndexOf('/') + 1);
    }
}
