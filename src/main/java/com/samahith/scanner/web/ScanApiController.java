package com.samahith.scanner.web;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.samahith.scanner.report.ReportRenderer;
import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.scan.ScanRun;
import com.samahith.scanner.scan.ScanService;
import com.samahith.scanner.scan.ScanSnapshot;
import com.samahith.scanner.scan.ScanStore;
import com.samahith.scanner.web.dto.CreateScanRequest;
import com.samahith.scanner.web.dto.DtoMapper;
import com.samahith.scanner.web.dto.FindingDto;
import com.samahith.scanner.web.dto.PageDto;
import com.samahith.scanner.web.dto.ScanAcceptedDto;
import com.samahith.scanner.web.dto.ScanDto;
import com.samahith.scanner.web.dto.ScanSummaryDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Scans API, documented in docs/API.md. Scans run asynchronously: POST returns 202 with an id,
 * then clients poll {@code GET /api/scans/{id}} until the status is final.
 */
@RestController
@RequestMapping("/api/scans")
public class ScanApiController {

    static final int MAX_PAGE_SIZE = 100;

    private final ScanService scanService;
    private final ScanStore store;
    private final ReportRenderer renderer;
    private final ClientIpResolver clientIp;

    public ScanApiController(ScanService scanService, ScanStore store, ReportRenderer renderer,
                             ClientIpResolver clientIp) {
        this.scanService = scanService;
        this.store = store;
        this.renderer = renderer;
        this.clientIp = clientIp;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ScanAcceptedDto> start(@Valid @RequestBody CreateScanRequest request,
                                                 HttpServletRequest http) {
        ScanRun run = scanService.submit(request.targetName(), request.profile(), clientIp.resolve(http));
        ScanSnapshot s = run.snapshot();
        return ResponseEntity.accepted()
                .location(URI.create("/api/scans/" + s.id()))
                .body(new ScanAcceptedDto(s.id(), s.status().name()));
    }

    /**
     * Retained scans, newest first.
     *
     * @param target only scans of this target
     * @param status only scans with this status
     */
    @GetMapping
    public PageDto<ScanSummaryDto> list(@RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        @RequestParam(required = false) String target,
                                        @RequestParam(required = false) String status) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ScanExceptions.InvalidParameterException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        List<ScanSummaryDto> all = store.recent().stream()
                .map(ScanRun::snapshot)
                .filter(s -> target == null || target.isBlank() || s.targetName().equals(target))
                .filter(s -> status == null || status.isBlank() || s.status().name().equalsIgnoreCase(status))
                .map(DtoMapper::summary)
                .toList();
        return PageDto.of(all, page, size);
    }

    @GetMapping("/{id}")
    public ScanDto get(@PathVariable UUID id) {
        return DtoMapper.scan(snapshot(id));
    }

    /**
     * Findings of a scan, also while it runs, sorted by severity.
     *
     * @param severity comma-separated severities, e.g. "High,Medium"
     * @param owasp    category id or prefix, e.g. "A03"
     * @param q        text to search in check, URL and description
     */
    @GetMapping("/{id}/findings")
    public List<FindingDto> findings(@PathVariable UUID id,
                                     @RequestParam(required = false) String severity,
                                     @RequestParam(required = false) String owasp,
                                     @RequestParam(required = false) String q) {
        Set<String> severities = severity == null ? Set.of()
                : Arrays.stream(severity.split(",")).map(v -> v.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toSet());
        return DtoMapper.filterFindings(snapshot(id), severities, owasp, q);
    }

    @GetMapping("/{id}/findings/{findingId}")
    public FindingDto finding(@PathVariable UUID id, @PathVariable int findingId) {
        ScanSnapshot s = snapshot(id);
        if (findingId < 0 || findingId >= s.findings().size()) {
            throw new ScanExceptions.FindingNotFoundException();
        }
        return DtoMapper.finding(findingId, s.findings().get(findingId));
    }

    /** The finished scan as a standalone HTML report (409 while it is still running). */
    @GetMapping(path = "/{id}/report", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> htmlReport(@PathVariable UUID id) {
        ScanSnapshot s = snapshot(id);
        if (!s.status().isFinished()) {
            throw new ScanExceptions.ScanNotFinishedException();
        }
        return ResponseEntity.status(HttpStatus.OK)
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(renderer.render(s.toReport()));
    }

    private ScanSnapshot snapshot(UUID id) {
        return store.find(id).orElseThrow(ScanExceptions.ScanNotFoundException::new).snapshot();
    }
}
