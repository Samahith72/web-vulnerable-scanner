package com.samahith.scanner.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.Severity;
import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.scan.ScanReport;
import com.samahith.scanner.scan.ScanReportFixtures;
import com.samahith.scanner.scan.ScanService;
import com.samahith.scanner.scan.ScanStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** API and UI behavior with the scan itself mocked out. */
@SpringBootTest
@AutoConfigureMockMvc
class ScanApiControllerTest {

    private static final String XSS = "<script>xss_feedfacecafebeef</script>";

    @Autowired
    MockMvc mvc;

    @Autowired
    ScanStore store;

    @MockitoBean
    ScanService scanService;

    private ScanReport storedReport() {
        ScanReport report = ScanReportFixtures.withFindings("demo", List.of(new Finding("Reflected XSS", Severity.HIGH,
                Finding.A03, "http://test.com/search", "The payload '" + XSS + "' was returned unescaped.", "Escape")));
        store.save(report);
        return report;
    }

    @Test
    void postScanReturnsJsonReport() throws Exception {
        ScanReport report = storedReport();
        when(scanService.scan(eq("demo"), any())).thenReturn(report);

        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("{\"targetName\":\"demo\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/scans/" + report.id()))
                .andExpect(jsonPath("$.id").value(report.id().toString()))
                .andExpect(jsonPath("$.targetName").value("demo"))
                .andExpect(jsonPath("$.summary.High").value(1))
                .andExpect(jsonPath("$.findings[0].check").value("Reflected XSS"))
                .andExpect(jsonPath("$.findings[0].severity").value("High"));
    }

    @Test
    void rejectsUnknownTargets() throws Exception {
        when(scanService.scan(eq("http://169.254.169.254/"), any())).thenThrow(new ScanExceptions.UnknownTargetException());

        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetName\":\"http://169.254.169.254/\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("Unknown target")));
    }

    @Test
    void rejectsMissingOrMalformedBodies() throws Exception {
        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"http://evil.test/\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/scans").contentType(MediaType.TEXT_PLAIN).content("demo"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void rateLimitedScansGet429WithRetryAfter() throws Exception {
        when(scanService.scan(eq("demo"), any())).thenThrow(new ScanExceptions.RateLimitedException(120));

        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("{\"targetName\":\"demo\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "120"));
    }

    @Test
    void busyScannerGets503() throws Exception {
        when(scanService.scan(eq("demo"), any())).thenThrow(new ScanExceptions.ScannerBusyException());

        mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("{\"targetName\":\"demo\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void htmlReportEscapesFindings() throws Exception {
        ScanReport report = storedReport();

        mvc.perform(get("/api/scans/{id}/report", report.id()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(not(containsString(XSS))))
                .andExpect(content().string(containsString("&lt;script&gt;xss_feedfacecafebeef&lt;/script&gt;")));
    }

    @Test
    void jsonReportAndListing() throws Exception {
        ScanReport report = storedReport();

        mvc.perform(get("/api/scans/{id}", report.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].check").value("Reflected XSS"));
        mvc.perform(get("/api/scans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(report.id().toString()));
    }

    @Test
    void unknownScanIdsAre404() throws Exception {
        mvc.perform(get("/api/scans/{id}/report", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/scans/not-a-uuid/report")).andExpect(status().isNotFound());
    }

    @Test
    void listsConfiguredTargets() throws Exception {
        mvc.perform(get("/api/targets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("demo"))
                .andExpect(jsonPath("$[0].url").value("/demo/"));
    }

    @Test
    void scannerPagesSendSecurityHeaders() throws Exception {
        for (String path : List.of("/", "/api/targets", "/actuator/health")) {
            mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", SecurityHeadersFilter.CSP))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"));
        }
    }

    @Test
    void uiOffersADropdownNotAFreeTextUrl() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<select id=\"targetName\" name=\"targetName\">")))
                .andExpect(content().string(containsString("<option value=\"demo\">")))
                .andExpect(content().string(not(containsString("type=\"url\""))))
                .andExpect(content().string(not(containsString("type=\"text\""))));
    }

    @Test
    void uiScanRedirectsToTheReport() throws Exception {
        ScanReport report = storedReport();
        when(scanService.scan(eq("demo"), any())).thenReturn(report);

        mvc.perform(post("/scans").param("targetName", "demo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/api/scans/" + report.id() + "/report"));
    }

    @Test
    void uiRefusesCrossSitePosts() throws Exception {
        mvc.perform(post("/scans").param("targetName", "demo")
                        .header("Origin", "https://evil.example").header("Host", "scanner.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void uiShowsUnknownTargetErrors() throws Exception {
        when(scanService.scan(eq("nope"), any())).thenThrow(new ScanExceptions.UnknownTargetException());

        mvc.perform(post("/scans").param("targetName", "nope"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Unknown target")));
    }
}
