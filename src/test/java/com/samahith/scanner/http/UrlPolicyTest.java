package com.samahith.scanner.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Scope and SSRF rules. DNS is faked, so no test touches the network. */
class UrlPolicyTest {

    /** Fake DNS: public.test is public; the rest point at internal addresses. */
    private static final Map<String, String> DNS = Map.of(
            "public.test", "93.184.215.14",
            "metadata.test", "169.254.169.254",
            "intranet.test", "10.1.2.3",
            "rebind.test", "127.0.0.1",
            "v6local.test", "fd00::1");

    private static InetAddress[] fakeDns(String host) throws UnknownHostException {
        String ip = DNS.get(host);
        if (ip == null && !host.matches("[0-9.]+|\\[.*]")) {
            throw new UnknownHostException(host);
        }
        return new InetAddress[] {InetAddress.getByName(ip != null ? ip : host)};
    }

    private static UrlPolicy policy(String base) {
        return new UrlPolicy(URI.create(base), false, false, UrlPolicyTest::fakeDns);
    }

    @Test
    void allowsPublicTargetInsideItsPath() {
        UrlPolicy p = policy("http://public.test/app/");

        assertThatCode(() -> p.check(URI.create("http://public.test/app/page?x=1"))).doesNotThrowAnyException();
        assertThatCode(() -> p.check(URI.create("http://public.test/app"))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://public.test/other/",          // outside the path prefix
            "http://public.test/app/../admin",    // escapes via dot segments
            "http://public.test/app/%2e%2e/admin", // escapes via encoded dots
            "http://public.test/application",     // shares the prefix string but not the directory
            "https://public.test/app/",            // different scheme
            "http://public.test:8080/app/",        // different port
            "http://evil.test/app/",               // different host
            "http://user:pw@public.test/app/",     // embedded credentials
            "file:///etc/passwd",
            "ftp://public.test/app/",
            "javascript:alert(1)",
    })
    void rejectsUrlsOutsideTheTargetScope(String url) {
        UrlPolicy p = policy("http://public.test/app/");

        assertThat(p.inScope(URI.create(url))).isFalse();
        assertThatThrownBy(() -> p.check(URI.create(url))).isInstanceOf(PolicyViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://169.254.169.254/latest/meta-data/",
            "http://metadata.test/",
            "http://127.0.0.1/",
            "http://rebind.test/",
            "http://10.0.0.5/",
            "http://intranet.test/",
            "http://172.16.0.1/",
            "http://192.168.1.1/",
            "http://100.64.0.1/",
            "http://0.0.0.0/",
            "http://[::1]/",
            "http://[fe80::1]/",
            "http://v6local.test/",
            "http://[::ffff:169.254.169.254]/",
    })
    void blocksPrivateLoopbackAndLinkLocalAddresses(String target) {
        UrlPolicy p = policy(target);

        assertThatThrownBy(() -> p.check(URI.create(target)))
                .isInstanceOf(PolicyViolationException.class)
                .hasMessageContaining("not public");
    }

    @Test
    void unresolvableHostIsBlocked() {
        UrlPolicy p = policy("http://does-not-exist.test/");

        assertThatThrownBy(() -> p.check(URI.create("http://does-not-exist.test/")))
                .isInstanceOf(PolicyViolationException.class);
    }

    @Test
    void demoTargetMayUseLoopbackButNothingElsePrivate() throws Exception {
        UrlPolicy demo = new UrlPolicy(URI.create("http://127.0.0.1:8080/demo/"), true, false, UrlPolicyTest::fakeDns);

        demo.check(URI.create("http://127.0.0.1:8080/demo/search?q=x"));
        assertThatThrownBy(() -> demo.check(URI.create("http://127.0.0.1:8080/actuator/health")))
                .isInstanceOf(PolicyViolationException.class);
        assertThatThrownBy(() -> demo.check(URI.create("http://169.254.169.254/")))
                .isInstanceOf(PolicyViolationException.class);

        UrlPolicy demoOnMetadata = new UrlPolicy(URI.create("http://169.254.169.254/"), true, false, UrlPolicyTest::fakeDns);
        assertThatThrownBy(() -> demoOnMetadata.check(URI.create("http://169.254.169.254/")))
                .isInstanceOf(PolicyViolationException.class);
    }

    @Test
    void allowPrivateNetworksIsAnExplicitOptIn() throws Exception {
        UrlPolicy local = new UrlPolicy(URI.create("http://intranet.test/"), false, true, UrlPolicyTest::fakeDns);

        local.check(URI.create("http://intranet.test/page"));
    }

    @Test
    void restrictedAddressClassification() throws Exception {
        assertThat(UrlPolicy.isRestricted(InetAddress.getByName("8.8.8.8"))).isFalse();
        assertThat(UrlPolicy.isRestricted(InetAddress.getByName("2606:4700::1111"))).isFalse();
        assertThat(UrlPolicy.isRestricted(InetAddress.getByName("169.254.169.254"))).isTrue();
        assertThat(UrlPolicy.isRestricted(InetAddress.getByName("64:ff9b::a9fe:a9fe"))).isTrue();
        assertThat(UrlPolicy.isRestricted(InetAddress.getByName("255.255.255.255"))).isTrue();
    }
}
