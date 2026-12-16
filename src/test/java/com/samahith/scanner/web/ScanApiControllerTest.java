package com.samahith.scanner.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.scan.ScanPhase;
import com.samahith.scanner.scan.ScanRun;
import com.samahith.scanner.scan.ScanRunFixtures;
import com.samahith.scanner.scan.ScanService;
import com.samahith.scanner.scan.ScanStore;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Every API endpoint, with the scan execution mocked out and scan state put in the store directly. */
@SpringBootTest(properties = {
        "scanner.targets[0].name=demo",
        "scanner.targets[0].demo=true",
        "scanner.targets[0].description=Built-in demo",
        "scanner.targets[1].name=lab",
        "scanner.targets[1].url=http://lab.example.com/secret-path/",
        "scanner.targets[1].auth=dvwa",
        "scanner.targets[1].username=admin",
        "scanner.targets[1].password=hunter2",
        "scanner.targets[1].description=Private lab"})
@AutoConfigureMockMvc
class ScanApiControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ScanStore store;

    @MockitoBean
    ScanService scanService;

    private ScanRun stored(ScanRun run) {
        store.save(run);
        return run;
    }

    private ScanRun completed() {
        return stored(ScanRunFixtures.completed("demo", ScanRunFixtures.mixedFindings()));
    }

    @Nested
    class StartScan {

        private static final String DEMO = "{\"targetName\":\"demo\"}";

        @Test
        void returns202WithIdAndQueuedStatus() throws Exception {
            ScanRun run = ScanRunFixtures.queued("demo");
            when(scanService.submit(eq("demo"), isNull(), any())).thenReturn(run.snapshot());

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content(DEMO))
                    .andExpect(status().isAccepted())
                    .andExpect(header().string("Location", "/api/scans/" + run.id()))
                    .andExpect(jsonPath("$.id").value(run.id().toString()))
                    .andExpect(jsonPath("$.status").value("QUEUED"));
        }

        @Test
        void passesTheProfile() throws Exception {
            ScanRun run = ScanRunFixtures.queued("demo");
            when(scanService.submit(eq("demo"), eq("QUICK"), any())).thenReturn(run.snapshot());

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"demo\",\"profile\":\"QUICK\"}"))
                    .andExpect(status().isAccepted());
        }

        @Test
        void unknownTargetIs400() throws Exception {
            when(scanService.submit(eq("http://169.254.169.254/"), any(), any()))
                    .thenThrow(new ScanExceptions.UnknownTargetException());

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"http://169.254.169.254/\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value(containsString("Unknown target")));
        }

        @Test
        void unavailableProfileIs400() throws Exception {
            when(scanService.submit(eq("demo"), eq("FULL"), any()))
                    .thenThrow(new ScanExceptions.ProfileUnavailableException("The FULL profile is not available yet."));

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"targetName\":\"demo\",\"profile\":\"FULL\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value(containsString("not available yet")));
        }

        @Test
        void malformedBodiesAre400Or415() throws Exception {
            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"http://x/\"}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content("not json"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/scans").contentType(MediaType.TEXT_PLAIN).content("demo"))
                    .andExpect(status().isUnsupportedMediaType());
        }

        @Test
        void rateLimitIs429WithRetryAfter() throws Exception {
            when(scanService.submit(eq("demo"), any(), any())).thenThrow(new ScanExceptions.RateLimitedException(120));

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content(DEMO))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After", "120"))
                    .andExpect(jsonPath("$.retryAfterSeconds").value(120));
        }

        @Test
        void busyIs503WithRetryAfter() throws Exception {
            when(scanService.submit(eq("demo"), any(), any())).thenThrow(new ScanExceptions.ScannerBusyException());

            mvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content(DEMO))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().exists("Retry-After"))
                    .andExpect(jsonPath("$.retryAfterSeconds").exists());
        }
    }

    @Nested
    class ListScans {

        @Test
        void newestFirstWithPaging() throws Exception {
            ScanRun older = stored(ScanRunFixtures.completed("paging", ScanRunFixtures.mixedFindings()));
            ScanRun newer = stored(ScanRunFixtures.queued("paging"));

            mvc.perform(get("/api/scans").param("target", "paging").param("size", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].id").value(newer.id().toString()))
                    .andExpect(jsonPath("$.items[0].status").value("QUEUED"))
                    .andExpect(jsonPath("$.totalItems").value(2))
                    .andExpect(jsonPath("$.totalPages").value(2));
            mvc.perform(get("/api/scans").param("target", "paging").param("size", "1").param("page", "1"))
                    .andExpect(jsonPath("$.items[0].id").value(older.id().toString()))
                    .andExpect(jsonPath("$.items[0].totalFindings").value(4))
                    .andExpect(jsonPath("$.items[0].severityCounts.high").value(1))
                    .andExpect(jsonPath("$.items[0].owaspCounts[0].id").value("A01:2021"));
        }

        @Test
        void filtersByStatus() throws Exception {
            stored(ScanRunFixtures.completed("statusfilter", List.of()));
            stored(ScanRunFixtures.queued("statusfilter"));

            mvc.perform(get("/api/scans").param("target", "statusfilter").param("status", "completed"))
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].status").value("COMPLETED"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"size=0", "size=101", "page=-1"})
        void invalidPagingIs400(String param) throws Exception {
            String[] kv = param.split("=");
            mvc.perform(get("/api/scans").param(kv[0], kv[1])).andExpect(status().isBadRequest());
        }
    }

    @Nested
    class GetScan {

        @Test
        void runningScanShowsProgressButNoFindingsList() throws Exception {
            ScanRun run = stored(ScanRunFixtures.running("demo", ScanPhase.CRAWL, ScanRunFixtures.mixedFindings()));

            mvc.perform(get("/api/scans/{id}", run.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("RUNNING"))
                    .andExpect(jsonPath("$.plannedPhases").value(org.hamcrest.Matchers.contains(
                            "HEADERS", "CRAWL", "XSS", "CSRF", "JS")))
                    .andExpect(jsonPath("$.progress.phase").value("CRAWL"))
                    .andExpect(jsonPath("$.progress.pagesVisited").value(1))
                    .andExpect(jsonPath("$.progress.findingsSoFar").value(4))
                    .andExpect(jsonPath("$.startedAt").exists())
                    .andExpect(jsonPath("$.findings").value(nullValue()));
        }

        @Test
        void demoFindingsCarryARelativeDisplayUrlAndKeepTheFullUrl() throws Exception {
            ScanRun run = stored(ScanRunFixtures.completedDemo(List.of(new Finding("Reflected XSS",
                    com.samahith.scanner.check.Severity.HIGH, Finding.A03, "http://127.0.0.1:8080/demo/search?q=x",
                    "reflected", "Escape output"))));

            mvc.perform(get("/api/scans/{id}", run.id()))
                    .andExpect(jsonPath("$.findings[0].url").value("http://127.0.0.1:8080/demo/search?q=x"))
                    .andExpect(jsonPath("$.findings[0].displayUrl").value("/demo/search?q=x"));
            mvc.perform(get("/api/scans/{id}/findings/0", run.id()))
                    .andExpect(jsonPath("$.displayUrl").value("/demo/search?q=x"));
        }

        @Test
        void otherTargetsDisplayTheFullUrl() throws Exception {
            ScanRun run = completed();

            mvc.perform(get("/api/scans/{id}/findings", run.id()))
                    .andExpect(jsonPath("$[0].displayUrl").value("http://test.com/search?q=x"))
                    .andExpect(jsonPath("$[0].url").value("http://test.com/search?q=x"));
        }

        @Test
        void completedScanListsFindingsBySeverityWithStableIds() throws Exception {
            ScanRun run = completed();

            mvc.perform(get("/api/scans/{id}", run.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.durationMillis").isNumber())
                    .andExpect(jsonPath("$.formsFound").value(2))
                    .andExpect(jsonPath("$.severityCounts.high").value(1))
                    .andExpect(jsonPath("$.severityCounts.error").value(1))
                    .andExpect(jsonPath("$.findings[*].severity").value(org.hamcrest.Matchers.contains(
                            "High", "Medium", "Low", "Error")))
                    // ids are discovery order, so they survive sorting
                    .andExpect(jsonPath("$.findings[*].id").value(org.hamcrest.Matchers.contains(1, 2, 0, 3)))
                    .andExpect(jsonPath("$.findings[0].owasp.id").value("A03:2021"))
                    .andExpect(jsonPath("$.findings[0].owasp.name").value("Injection"))
                    .andExpect(jsonPath("$.findings[0].owasp.url").value("https://owasp.org/Top10/A03_2021-Injection/"))
                    .andExpect(jsonPath("$.findings[0].cwe").value(nullValue()))
                    .andExpect(jsonPath("$.findings[0].evidence").value(nullValue()))
                    .andExpect(jsonPath("$.findings[3].owasp").value(nullValue()));
        }

        @Test
        void unknownIdIs404() throws Exception {
            mvc.perform(get("/api/scans/{id}", UUID.randomUUID()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").exists());
            mvc.perform(get("/api/scans/not-a-uuid")).andExpect(status().isNotFound());
        }
    }

    @Nested
    class Findings {

        @Test
        void allFindingsSortedBySeverity() throws Exception {
            mvc.perform(get("/api/scans/{id}/findings", completed().id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(4)))
                    .andExpect(jsonPath("$[0].check").value("Reflected XSS"));
        }

        @Test
        void filtersBySeverityOwaspAndText() throws Exception {
            UUID id = completed().id();

            mvc.perform(get("/api/scans/{id}/findings", id).param("severity", "high"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].check").value("Reflected XSS"));
            mvc.perform(get("/api/scans/{id}/findings", id).param("severity", "High,Medium"))
                    .andExpect(jsonPath("$", hasSize(2)));
            mvc.perform(get("/api/scans/{id}/findings", id).param("owasp", "A01"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].check").value("Missing CSRF Token"));
            mvc.perform(get("/api/scans/{id}/findings", id).param("q", "CONTACT"))
                    .andExpect(jsonPath("$", hasSize(1)));
            mvc.perform(get("/api/scans/{id}/findings", id).param("severity", "Low").param("q", "csrf"))
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void liveFindingsAreAvailableWhileRunning() throws Exception {
            ScanRun run = stored(ScanRunFixtures.running("demo", ScanPhase.XSS, ScanRunFixtures.mixedFindings()));

            mvc.perform(get("/api/scans/{id}/findings", run.id())).andExpect(jsonPath("$", hasSize(4)));
        }

        @Test
        void singleFindingById() throws Exception {
            UUID id = completed().id();

            mvc.perform(get("/api/scans/{id}/findings/{f}", id, 1))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.check").value("Reflected XSS"))
                    .andExpect(jsonPath("$.description").value(containsString(ScanRunFixtures.XSS_PAYLOAD)));
            mvc.perform(get("/api/scans/{id}/findings/{f}", id, 99)).andExpect(status().isNotFound());
            mvc.perform(get("/api/scans/{id}/findings/{f}", id, -1)).andExpect(status().isNotFound());
        }

        @Test
        void unknownScanIs404() throws Exception {
            mvc.perform(get("/api/scans/{id}/findings", UUID.randomUUID())).andExpect(status().isNotFound());
            mvc.perform(get("/api/scans/{id}/findings/0", UUID.randomUUID())).andExpect(status().isNotFound());
        }
    }

    @Nested
    class HtmlReport {

        @Test
        void finishedScanRendersEscapedHtml() throws Exception {
            mvc.perform(get("/api/scans/{id}/report", completed().id()))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string(not(containsString(ScanRunFixtures.XSS_PAYLOAD))))
                    .andExpect(content().string(containsString("&lt;script&gt;xss_feedfacecafebeef&lt;/script&gt;")));
        }

        @Test
        void runningScanIs409() throws Exception {
            ScanRun run = stored(ScanRunFixtures.running("demo", ScanPhase.CRAWL, List.of()));

            mvc.perform(get("/api/scans/{id}/report", run.id())).andExpect(status().isConflict());
        }

        @Test
        void unknownScanIs404() throws Exception {
            mvc.perform(get("/api/scans/{id}/report", UUID.randomUUID())).andExpect(status().isNotFound());
        }
    }

    @Nested
    class Meta {

        @Test
        void targetsExposeNamesAndDescriptionsButNeverUrlsOrCredentials() throws Exception {
            mvc.perform(get("/api/targets"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].name").value("demo"))
                    .andExpect(jsonPath("$[0].demo").value(true))
                    .andExpect(jsonPath("$[1].name").value("lab"))
                    .andExpect(jsonPath("$[1].description").value("Private lab"))
                    .andExpect(jsonPath("$[1].demo").value(false))
                    .andExpect(content().string(not(containsString("lab.example.com"))))
                    .andExpect(content().string(not(containsString("secret-path"))))
                    .andExpect(content().string(not(containsString("hunter2"))))
                    .andExpect(content().string(not(containsString("admin"))))
                    .andExpect(content().string(not(containsString("url"))));
        }

        @Test
        void metaReportsVersionUptimeAndRetention() throws Exception {
            completed();

            mvc.perform(get("/api/meta"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value("2.0.0"))
                    .andExpect(jsonPath("$.uptimeSeconds").isNumber())
                    .andExpect(jsonPath("$.startedAt").exists())
                    .andExpect(jsonPath("$.retainedScans").value(org.hamcrest.Matchers.greaterThan(0)))
                    .andExpect(jsonPath("$.maxRetainedScans").value(50))
                    .andExpect(jsonPath("$.maxPagesPerScan").value(30))
                    .andExpect(jsonPath("$.rateLimit.maxScans").value(5))
                    .andExpect(jsonPath("$.rateLimit.windowSeconds").value(600))
                    .andExpect(jsonPath("$.profiles[0].name").value("QUICK"))
                    .andExpect(jsonPath("$.profiles[1].available").value(false));
        }
    }

    @Nested
    class SpaAndHeaders {

        @ParameterizedTest
        @ValueSource(strings = {"/", "/history", "/about", "/scans/new", "/scans/123", "/scans/123/findings/4"})
        void clientRoutesServeIndexHtml(String path) throws Exception {
            mvc.perform(get(path)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/nope", "/actuator/nope", "/assets/missing.js", "/favicon.ico"})
        void apiActuatorAndFilesAreNotRewritten(String path) throws Exception {
            mvc.perform(get(path)).andExpect(forwardedUrl(null));
        }

        @Test
        void apiResponsesSendTheStrictCsp() throws Exception {
            mvc.perform(get("/api/meta"))
                    .andExpect(header().string("Content-Security-Policy", SecurityHeadersFilter.CSP))
                    .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                    .andExpect(header().string("Content-Security-Policy", containsString("connect-src 'self'")))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"));
        }
    }
}
