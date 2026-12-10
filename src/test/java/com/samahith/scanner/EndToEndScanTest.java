package com.samahith.scanner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Starts the real server on a random port and scans through the API. The scanner reaches the
 * demo site over loopback, exactly as it does in production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "scanner.targets[0].name=demo",
        "scanner.targets[0].demo=true",
        "scanner.targets[1].name=blocked",
        "scanner.targets[1].url=http://10.0.0.1/"})
@AutoConfigureMockMvc
class EndToEndScanTest {

    private static final Set<String> FINAL = Set.of("COMPLETED", "FAILED", "TIMED_OUT");

    @Autowired
    MockMvc mvc;

    private String start(String target) throws Exception {
        String json = mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetName\":\"" + target + "\"}"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("QUEUED");
        return JsonPath.read(json, "$.id");
    }

    /** Polls the scan like the UI does and records every phase seen on the way. */
    private String awaitFinished(String id, List<String> phasesSeen) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (Instant.now().isBefore(deadline)) {
            String json = mvc.perform(get("/api/scans/{id}", id)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            String phase = JsonPath.read(json, "$.progress.phase");
            if (phase != null && (phasesSeen.isEmpty() || !phasesSeen.getLast().equals(phase))) {
                phasesSeen.add(phase);
            }
            if (FINAL.contains(JsonPath.<String>read(json, "$.status"))) {
                return json;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Scan " + id + " did not finish in time");
    }

    @Test
    void scansTheDemoSiteAndFindsEveryKindOfIssue() throws Exception {
        String id = start("demo");
        List<String> phases = new ArrayList<>();
        String json = awaitFinished(id, phases);

        assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("COMPLETED");
        assertThat(phases).isNotEmpty().last().isEqualTo("JS");
        assertThat(phases).isSubsetOf("HEADERS", "CRAWL", "XSS", "CSRF", "JS").doesNotContain("LOGIN");

        List<String> checks = JsonPath.read(json, "$.findings[*].check");
        assertThat(checks).contains(
                "Reflected XSS",
                "Missing CSRF Token",
                "Outdated JS Library",
                "Missing Header: Content-Security-Policy",
                "Missing Header: X-Frame-Options",
                "Missing Header: X-Content-Type-Options",
                "Missing Header: Referrer-Policy")
                // Plain http: HSTS is not expected. The contact form escapes its output.
                .doesNotContain("Missing Header: Strict-Transport-Security", "Scan Policy", "Header Check");
        assertThat(checks.stream().filter("Reflected XSS"::equals)).hasSize(1);
        assertThat(JsonPath.<Integer>read(json, "$.severityCounts.high")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(json, "$.progress.findingsSoFar")).isEqualTo(checks.size());

        List<String> xssUrls = JsonPath.read(json, "$.findings[?(@.check == 'Reflected XSS')].url");
        assertThat(xssUrls).singleElement().asString().endsWith("/demo/search");
        List<String> jsDescriptions = JsonPath.read(json, "$.findings[?(@.check == 'Outdated JS Library')].description");
        assertThat(jsDescriptions).singleElement().asString().contains("jquery v1.12.4", "CVE-2020-11022", "CVE-2015-9251");

        List<String> pages = JsonPath.read(json, "$.pagesCrawled");
        assertThat(pages).isNotEmpty().hasSizeLessThanOrEqualTo(30)
                .allSatisfy(p -> assertThat(p).contains("/demo"))
                .noneMatch(p -> p.contains("logout"));

        String high = mvc.perform(get("/api/scans/{id}/findings", id).param("severity", "High"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(high, "$[*].severity")).hasSize(3).containsOnly("High");

        String html = mvc.perform(get("/api/scans/{id}/report", id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Reflected XSS", "&lt;script&gt;xss_").doesNotContain("<script>xss_");
    }

    @Test
    void blockedTargetFails() throws Exception {
        String json = awaitFinished(start("blocked"), new ArrayList<>());

        assertThat(JsonPath.<String>read(json, "$.status")).isEqualTo("FAILED");
        assertThat(JsonPath.<String>read(json, "$.error")).contains("blocked by the scan policy");
        assertThat(JsonPath.<List<String>>read(json, "$.findings[*].check")).containsExactly("Scan Policy");
    }

    @Test
    void refusesAnythingNotOnTheAllowListAndUnavailableProfiles() throws Exception {
        for (String name : List.of("http://169.254.169.254/latest/meta-data/", "http://127.0.0.1:8080/", "dvwa", "DEMO")) {
            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"" + name + "\"}"))
                    .andExpect(status().isBadRequest());
        }
        for (String profile : List.of("FULL", "turbo")) {
            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"demo\",\"profile\":\"" + profile + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
