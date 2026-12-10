package com.samahith.scanner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Starts the real server on a random port and scans the built-in demo site through the API.
 * The scanner reaches the demo over loopback, exactly as it does in production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class EndToEndScanTest {

    @Autowired
    MockMvc mvc;

    @Test
    void scansTheDemoSiteAndFindsEveryKindOfIssue() throws Exception {
        String json = mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetName\":\"demo\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        List<String> checks = JsonPath.read(json, "$.findings[*].check");
        assertThat(checks).contains(
                "Reflected XSS",
                "Missing CSRF Token",
                "Outdated JS Library",
                "Missing Header: Content-Security-Policy",
                "Missing Header: X-Frame-Options",
                "Missing Header: X-Content-Type-Options",
                "Missing Header: Referrer-Policy");
        // Plain http: HSTS is not expected.
        assertThat(checks).doesNotContain("Missing Header: Strict-Transport-Security");
        // The contact form escapes its output; only the search form reflects.
        assertThat(checks.stream().filter("Reflected XSS"::equals)).hasSize(1);
        assertThat(checks).doesNotContain("Scan Policy", "Header Check");

        List<String> xssUrls = JsonPath.read(json, "$.findings[?(@.check == 'Reflected XSS')].url");
        assertThat(xssUrls).singleElement().asString().endsWith("/demo/search");
        List<String> jsDescriptions = JsonPath.read(json, "$.findings[?(@.check == 'Outdated JS Library')].description");
        assertThat(jsDescriptions).singleElement().asString().contains("jquery v1.12.4", "CVE-2020-11022", "CVE-2015-9251");

        List<String> pages = JsonPath.read(json, "$.pagesCrawled");
        assertThat(pages).isNotEmpty()
                .allSatisfy(p -> assertThat(p).contains("/demo"))
                .noneMatch(p -> p.contains("logout"));
        assertThat(pages.size()).isLessThanOrEqualTo(30);

        String id = JsonPath.read(json, "$.id");
        String html = mvc.perform(get("/api/scans/{id}/report", id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Reflected XSS", "&lt;script&gt;xss_").doesNotContain("<script>xss_");
    }

    @Test
    void refusesAnythingNotOnTheAllowList() throws Exception {
        for (String name : List.of("http://169.254.169.254/latest/meta-data/", "http://127.0.0.1:8080/", "dvwa", "DEMO")) {
            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"" + name + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
