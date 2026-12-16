package com.samahith.scanner.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {

    private static MockHttpServletRequest request(String peer, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(peer);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }

    @Nested
    class TrustedProxyHops {

        @Test
        void withoutAHeaderSettingUsesThePeerAndIgnoresForwardedFor() {
            ClientIpResolver resolver = new ClientIpResolver("", 1);

            assertThat(resolver.resolve(request("10.0.0.5", "203.0.113.9"))).isEqualTo("10.0.0.5");
        }

        @Test
        void oneHopTakesTheRightMostEntry() {
            ClientIpResolver resolver = new ClientIpResolver("X-Forwarded-For", 1);

            // The client forged the first entry; Render's proxy appended the real address.
            assertThat(resolver.resolve(request("10.0.0.5", "1.2.3.4, 198.51.100.7"))).isEqualTo("198.51.100.7");
        }

        @Test
        void twoHopsTakeTheSecondEntryFromTheRight() {
            ClientIpResolver resolver = new ClientIpResolver("X-Forwarded-For", 2);

            // client-forged, client (added by the CDN), CDN (added by the load balancer)
            assertThat(resolver.resolve(request("10.0.0.5", "1.2.3.4, 198.51.100.7, 192.0.2.1")))
                    .isEqualTo("198.51.100.7");
        }

        @Test
        void fewerEntriesThanHopsFallsBackToThePeer() {
            ClientIpResolver resolver = new ClientIpResolver("X-Forwarded-For", 2);

            assertThat(resolver.resolve(request("10.0.0.5", "198.51.100.7"))).isEqualTo("10.0.0.5");
        }

        @Test
        void aMissingBlankOrOversizedEntryFallsBackToThePeer() {
            ClientIpResolver resolver = new ClientIpResolver("X-Forwarded-For", 1);

            assertThat(resolver.resolve(request("10.0.0.5", null))).isEqualTo("10.0.0.5");
            assertThat(resolver.resolve(request("10.0.0.5", "198.51.100.7, "))).isEqualTo("10.0.0.5");
            assertThat(resolver.resolve(request("10.0.0.5", "x".repeat(65)))).isEqualTo("10.0.0.5");
        }

        @Test
        void rejectsFewerThanOneHop() {
            assertThatThrownBy(() -> new ClientIpResolver("X-Forwarded-For", 0))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("trusted-proxy-hops");
        }
    }

    @Nested
    class Logging {

        @Test
        void logsTheResolvedClientAtDebug() {
            Logger logger = (Logger) LoggerFactory.getLogger(ClientIpResolver.class);
            ListAppender<ILoggingEvent> appender = new ListAppender<>();
            appender.start();
            Level previous = logger.getLevel();
            logger.setLevel(Level.DEBUG);
            logger.addAppender(appender);
            try {
                new ClientIpResolver("X-Forwarded-For", 1).resolve(request("10.0.0.5", "1.2.3.4, 198.51.100.7"));
            } finally {
                logger.detachAppender(appender);
                logger.setLevel(previous);
            }

            assertThat(appender.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
                assertThat(event.getFormattedMessage()).contains("198.51.100.7").contains("peer 10.0.0.5");
            });
        }
    }
}
