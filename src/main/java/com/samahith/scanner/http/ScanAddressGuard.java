package com.samahith.scanner.http;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Closes the DNS-rebinding gap between {@link UrlPolicy} and {@link java.net.http.HttpClient}.
 *
 * <p>{@code UrlPolicy} resolves a host and checks its addresses, but the HTTP client resolves
 * the host again when it connects. A hostile DNS server could answer with a public address
 * the first time and with, say, 169.254.169.254 the second. While a scan request is in
 * flight, its address rule is attached to the threads doing the work (the caller, and the
 * HTTP client's executor through {@link #propagating}). {@link ScanInetAddressResolverProvider},
 * installed JVM-wide, then rejects any lookup whose answer the rule forbids, so the connection
 * is never made. Lookups outside a scan are not affected.
 */
public final class ScanAddressGuard {

    /** Whether a resolved address may be connected to during the current scan. */
    @FunctionalInterface
    public interface AddressRule {
        boolean permits(InetAddress address);
    }

    /** A call that may do I/O. */
    @FunctionalInterface
    public interface IoCall<T> {
        T call() throws IOException, InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(ScanAddressGuard.class);
    private static final ThreadLocal<AddressRule> RULE = new ThreadLocal<>();
    /** Lookups rejected so far; read by tests. */
    static final AtomicLong rejections = new AtomicLong();
    private static volatile boolean providerActive;

    private ScanAddressGuard() {
    }

    /** Runs {@code call} with {@code rule} applied to every DNS lookup on this thread. */
    public static <T> T with(AddressRule rule, IoCall<T> call) throws IOException, InterruptedException {
        AddressRule previous = RULE.get();
        RULE.set(rule);
        try {
            return call.call();
        } finally {
            restore(previous);
        }
    }

    /** An executor that applies {@code rule} while running each task. */
    public static Executor propagating(AddressRule rule, Executor delegate) {
        return task -> delegate.execute(() -> {
            AddressRule previous = RULE.get();
            RULE.set(rule);
            try {
                task.run();
            } finally {
                restore(previous);
            }
        });
    }

    private static void restore(AddressRule previous) {
        if (previous == null) {
            RULE.remove();
        } else {
            RULE.set(previous);
        }
    }

    /** Called by the resolver after every successful lookup. */
    static void check(String host, List<InetAddress> addresses) throws UnknownHostException {
        AddressRule rule = RULE.get();
        if (rule == null) {
            return;
        }
        for (InetAddress address : addresses) {
            if (!rule.permits(address)) {
                rejections.incrementAndGet();
                log.warn("Blocked a scan connection: {} resolved to {} at connect time (possible DNS rebinding)",
                        host, address.getHostAddress());
                throw new UnknownHostException(host + ": resolved to " + address.getHostAddress()
                        + ", which the scan's address policy forbids");
            }
        }
    }

    static void markProviderActive() {
        providerActive = true;
    }

    /**
     * Fails unless the JDK is using {@link ScanInetAddressResolverProvider}. Without it the
     * rebinding protection would silently be missing, so the application refuses to start.
     */
    public static void requireProvider() {
        try {
            InetAddress.getAllByName("localhost"); // loads the JVM's resolver if nothing has yet
        } catch (UnknownHostException ignored) {
            // the provider is still installed even if localhost does not resolve
        }
        if (!providerActive) {
            throw new IllegalStateException("The DNS-rebinding guard (" + ScanInetAddressResolverProvider.class.getName()
                    + ") is not installed as the JVM's InetAddressResolverProvider; refusing to start.");
        }
    }
}
