package com.samahith.scanner.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.junit5.StartStop;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The connect-time address check. The host names end in .test, which real DNS never
 * resolves, so a successful lookup proves the request went through
 * {@link ScanInetAddressResolverProvider}.
 */
class DnsRebindingTest {

    private static final InetAddress PUBLIC = address(93, 184, 216, 34);
    private static final InetAddress METADATA = address(169, 254, 169, 254);
    private static final InetAddress LOOPBACK = address(127, 0, 0, 1);

    @StartStop
    final MockWebServer server = new MockWebServer();

    @AfterEach
    void clearAnswers() {
        ScanInetAddressResolverProvider.testAnswers = null;
    }

    private static InetAddress address(int a, int b, int c, int d) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d});
        } catch (UnknownHostException e) {
            throw new AssertionError(e);
        }
    }

    private static String uniqueHost(String label) {
        return label + "-" + UUID.randomUUID() + ".test"; // never cached by an earlier test
    }

    /** One DNS server for both lookups, answering in turn. */
    private static UrlPolicy.HostResolver answering(String host, InetAddress... answers) {
        AtomicInteger calls = new AtomicInteger();
        UrlPolicy.HostResolver dns = h -> new InetAddress[] {answers[Math.min(calls.getAndIncrement(), answers.length - 1)]};
        ScanInetAddressResolverProvider.testAnswers = h -> {
            if (!h.equals(host)) {
                return null;
            }
            try {
                return List.of(dns.resolve(h));
            } catch (UnknownHostException e) {
                throw new AssertionError(e);
            }
        };
        return dns;
    }

    @Test
    void theResolverProviderIsInstalled() {
        ScanAddressGuard.requireProvider();
    }

    @Test
    void aPublicAnswerThenTheMetadataAddressFailsTheRequest() {
        String host = uniqueHost("rebind");
        UrlPolicy.HostResolver dns = answering(host, PUBLIC, METADATA);
        UrlPolicy policy = new UrlPolicy(URI.create("http://" + host + "/"), false, false, dns);
        long rejectedBefore = ScanAddressGuard.rejections.get();

        try (ScanHttpClient http = new ScanHttpClient(policy, HttpSettings.defaults())) {
            assertThatThrownBy(() -> http.get(URI.create("http://" + host + "/"))).isInstanceOf(IOException.class);
        }

        // UrlPolicy saw the public answer; the client's own lookup got the metadata address and was refused.
        assertThat(ScanAddressGuard.rejections.get()).isEqualTo(rejectedBefore + 1);
    }

    @Test
    void aRebindToLoopbackNeverReachesTheServer() {
        String host = uniqueHost("loop");
        UrlPolicy.HostResolver dns = answering(host, PUBLIC, LOOPBACK);
        URI target = URI.create("http://" + host + ":" + server.getPort() + "/");
        UrlPolicy policy = new UrlPolicy(target, false, false, dns);

        try (ScanHttpClient http = new ScanHttpClient(policy, HttpSettings.defaults())) {
            assertThatThrownBy(() -> http.get(target)).isInstanceOf(IOException.class);
        }

        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void theDemoTargetMayStillConnectToLoopbackByName() throws Exception {
        String host = uniqueHost("demo");
        UrlPolicy.HostResolver dns = answering(host, LOOPBACK);
        URI target = URI.create("http://" + host + ":" + server.getPort() + "/");
        server.enqueue(new MockResponse.Builder().body("ok").build());

        try (ScanHttpClient http = new ScanHttpClient(new UrlPolicy(target, true, false, dns), HttpSettings.defaults())) {
            assertThat(http.get(target).status()).isEqualTo(200);
        }
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void lookupsOutsideAScanAreNotFiltered() throws Exception {
        String host = uniqueHost("plain");
        answering(host, METADATA);

        assertThat(InetAddress.getAllByName(host)).containsExactly(METADATA);
    }
}
