package com.samahith.scanner.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.samahith.scanner.report.ReportRenderer;
import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.scan.ScanReport;
import com.samahith.scanner.scan.ScanService;
import com.samahith.scanner.scan.ScanStore;
import com.samahith.scanner.target.TargetRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * JSON API. Scans are requested by target <em>name</em> only; there is no way to pass a URL.
 */
@RestController
@RequestMapping("/api")
public class ScanApiController {

    /** Body of POST /api/scans. Any other property (such as a URL) is ignored. */
    public record ScanRequest(@NotBlank @Size(max = 64) String targetName) {
    }

    private final ScanService scanService;
    private final ScanStore store;
    private final TargetRegistry targets;
    private final ReportRenderer renderer;
    private final ClientIpResolver clientIp;

    public ScanApiController(ScanService scanService, ScanStore store, TargetRegistry targets,
                             ReportRenderer renderer, ClientIpResolver clientIp) {
        this.scanService = scanService;
        this.store = store;
        this.targets = targets;
        this.renderer = renderer;
        this.clientIp = clientIp;
    }

    @GetMapping("/targets")
    public List<TargetRegistry.TargetInfo> targets() {
        return targets.list();
    }

    /** Runs a scan synchronously and returns its report. */
    @PostMapping(path = "/scans", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ScanReport> scan(@Valid @RequestBody ScanRequest request, HttpServletRequest http) {
        ScanReport report = scanService.scan(request.targetName(), clientIp.resolve(http));
        return ResponseEntity.created(URI.create("/api/scans/" + report.id())).body(report);
    }

    @GetMapping("/scans")
    public List<ScanReport.Summary> recent() {
        return store.recent().stream().map(ScanReport::toSummary).toList();
    }

    @GetMapping("/scans/{id}")
    public ScanReport report(@PathVariable UUID id) {
        return store.find(id).orElseThrow(ScanExceptions.ScanNotFoundException::new);
    }

    @GetMapping(path = "/scans/{id}/report", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> htmlReport(@PathVariable UUID id) {
        ScanReport report = store.find(id).orElseThrow(ScanExceptions.ScanNotFoundException::new);
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .body(renderer.render(report));
    }
}
