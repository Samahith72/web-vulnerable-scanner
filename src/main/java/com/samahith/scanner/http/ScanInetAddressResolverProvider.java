package com.samahith.scanner.http;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The JVM's host-name resolver, registered in
 * {@code META-INF/services/java.net.spi.InetAddressResolverProvider}. It delegates to the
 * built-in resolver and, while a scan request is in flight, rejects answers the scan's
 * address rule forbids. See {@link ScanAddressGuard}.
 */
public final class ScanInetAddressResolverProvider extends InetAddressResolverProvider {

    /** Tests only: answers for chosen host names (null means "use the built-in resolver"). */
    static volatile Function<String, List<InetAddress>> testAnswers;

    @Override
    public InetAddressResolver get(Configuration configuration) {
        InetAddressResolver builtin = configuration.builtinResolver();
        ScanAddressGuard.markProviderActive();
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy policy) throws UnknownHostException {
                Function<String, List<InetAddress>> answers = testAnswers;
                List<InetAddress> addresses = answers != null ? answers.apply(host) : null;
                if (addresses == null) {
                    addresses = builtin.lookupByName(host, policy).toList();
                }
                ScanAddressGuard.check(host, addresses);
                return addresses.stream();
            }

            @Override
            public String lookupByAddress(byte[] addr) throws UnknownHostException {
                return builtin.lookupByAddress(addr);
            }
        };
    }

    @Override
    public String name() {
        return "web-vulnerable-scanner address guard";
    }
}
