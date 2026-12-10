package com.samahith.scanner.demo;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class DemoSiteTest {

    @Autowired
    MockMvc mvc;

    private static RequestPostProcessor from(String remoteAddr) {
        return request -> {
            request.setRemoteAddr(remoteAddr);
            return request;
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"/demo", "/demo/", "/demo/search?q=x", "/demo/contact", "/demo/js/jquery-1.12.4.min.js"})
    void hiddenFromNonLoopbackClients(String path) throws Exception {
        mvc.perform(get(path).with(from("203.0.113.7"))).andExpect(status().isNotFound());
    }

    @Test
    void forwardedHeadersCannotFakeLoopback() throws Exception {
        mvc.perform(get("/demo/").with(from("203.0.113.7"))
                        .header("X-Forwarded-For", "127.0.0.1")
                        .header("X-Real-IP", "127.0.0.1")
                        .header("Forwarded", "for=127.0.0.1"))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "127.0.0.2", "0:0:0:0:0:0:0:1"})
    void servedToLoopbackClients(String remoteAddr) throws Exception {
        mvc.perform(get("/demo/").with(from(remoteAddr)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jquery-1.12.4.min.js")));
    }

    @Test
    void searchReflectsInputUnescapedAndSendsNoSecurityHeaders() throws Exception {
        mvc.perform(get("/demo/search").param("q", "<b>hi</b>").with(from("127.0.0.1")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Results for: <b>hi</b>")))
                .andExpect(header().doesNotExist("Content-Security-Policy"))
                .andExpect(header().doesNotExist("X-Frame-Options"))
                .andExpect(header().doesNotExist("X-Content-Type-Options"))
                .andExpect(header().doesNotExist("Referrer-Policy"));
    }

    @Test
    void contactFormHasNoCsrfToken() throws Exception {
        mvc.perform(get("/demo/contact").with(from("127.0.0.1")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<form action=\"contact\" method=\"post\">")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("token"))));
    }

    @Test
    void loopbackLiteralCheck() {
        org.assertj.core.api.Assertions.assertThat(DemoLoopbackFilter.isLoopback("127.0.0.1")).isTrue();
        org.assertj.core.api.Assertions.assertThat(DemoLoopbackFilter.isLoopback("::1")).isTrue();
        org.assertj.core.api.Assertions.assertThat(DemoLoopbackFilter.isLoopback("localhost")).isFalse();
        org.assertj.core.api.Assertions.assertThat(DemoLoopbackFilter.isLoopback("10.0.0.1")).isFalse();
        org.assertj.core.api.Assertions.assertThat(DemoLoopbackFilter.isLoopback(null)).isFalse();
    }
}
