package com.samahith.scanner.web.dto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.samahith.scanner.check.Finding;
import com.samahith.scanner.check.Severity;
import com.samahith.scanner.scan.ScanSnapshot;
import com.samahith.scanner.target.TargetRegistry;

/** Converts domain objects into API DTOs. The only place that knows both shapes. */
public final class DtoMapper {

    /** OWASP Top 10 (2021) category pages, by category id. */
    private static final Map<String, String> OWASP_URLS = Map.of(
            "A01:2021", "https://owasp.org/Top10/A01_2021-Broken_Access_Control/",
            "A02:2021", "https://owasp.org/Top10/A02_2021-Cryptographic_Failures/",
            "A03:2021", "https://owasp.org/Top10/A03_2021-Injection/",
            "A04:2021", "https://owasp.org/Top10/A04_2021-Insecure_Design/",
            "A05:2021", "https://owasp.org/Top10/A05_2021-Security_Misconfiguration/",
            "A06:2021", "https://owasp.org/Top10/A06_2021-Vulnerable_and_Outdated_Components/",
            "A07:2021", "https://owasp.org/Top10/A07_2021-Identification_and_Authentication_Failures/",
            "A08:2021", "https://owasp.org/Top10/A08_2021-Software_and_Data_Integrity_Failures/",
            "A09:2021", "https://owasp.org/Top10/A09_2021-Security_Logging_and_Monitoring_Failures/",
            "A10:2021", "https://owasp.org/Top10/A10_2021-Server-Side_Request_Forgery_%28SSRF%29/");

    /** Findings sorted High → Error, then in discovery order. */
    private static final Comparator<FindingDto> BY_SEVERITY = Comparator
            .comparing((FindingDto f) -> Severity.valueOf(f.severity().toUpperCase(Locale.ROOT)))
            .thenComparingInt(FindingDto::id);

    private DtoMapper() {
    }

    public static ScanDto scan(ScanSnapshot s) {
        List<FindingDto> findings = findings(s);
        boolean finished = s.status().isFinished();
        return new ScanDto(s.id(), s.targetName(), s.profile().name(),
                s.plannedPhases().stream().map(Enum::name).toList(), s.status().name(), progress(s),
                s.queuedAt(), s.startedAt(), s.finishedAt(), s.durationMillis(), s.formsFound(), s.pagesVisited(),
                severityCounts(s.findings()), owaspCounts(s.findings()), s.error(),
                finished ? findings.stream().sorted(BY_SEVERITY).toList() : null);
    }

    public static ScanSummaryDto summary(ScanSnapshot s) {
        return new ScanSummaryDto(s.id(), s.targetName(), s.profile().name(), s.status().name(),
                s.phase() == null ? null : s.phase().name(), s.queuedAt(), s.startedAt(), s.finishedAt(),
                s.durationMillis(), s.pagesVisited().size(), s.findings().size(), severityCounts(s.findings()),
                owaspCounts(s.findings()));
    }

    public static ProgressDto progress(ScanSnapshot s) {
        return new ProgressDto(s.phase() == null ? null : s.phase().name(), s.pagesVisited().size(),
                s.findings().size());
    }

    /** All findings of a scan with their ids, in discovery order. */
    public static List<FindingDto> findings(ScanSnapshot s) {
        List<Finding> list = s.findings();
        return IntStream.range(0, list.size()).mapToObj(i -> finding(s, i, list.get(i))).toList();
    }

    /**
     * Findings matching every given filter, sorted by severity.
     *
     * @param severities severity labels, case-insensitive; empty for all
     * @param owasp      category id or prefix such as "A03" or "A03:2021"; null for all
     * @param query      case-insensitive text searched in check, URL and description; null for all
     */
    public static List<FindingDto> filterFindings(ScanSnapshot s, Set<String> severities, String owasp, String query) {
        Set<String> sev = severities.stream().map(v -> v.trim().toLowerCase(Locale.ROOT))
                .filter(v -> !v.isEmpty()).collect(Collectors.toSet());
        Predicate<FindingDto> match = f -> sev.isEmpty() || sev.contains(f.severity().toLowerCase(Locale.ROOT));
        if (owasp != null && !owasp.isBlank()) {
            String prefix = owasp.trim().toUpperCase(Locale.ROOT);
            match = match.and(f -> f.owasp() != null && f.owasp().id().toUpperCase(Locale.ROOT).startsWith(prefix));
        }
        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase(Locale.ROOT);
            match = match.and(f -> contains(f.check(), q) || contains(f.url(), q) || contains(f.description(), q));
        }
        return findings(s).stream().filter(match).sorted(BY_SEVERITY).toList();
    }

    public static FindingDto finding(ScanSnapshot s, int id, Finding f) {
        return new FindingDto(id, f.check(), f.severity().label(), owasp(f.owasp()), null, f.url(),
                s.displayUrl(f.url()), f.description(), f.recommendation(), null);
    }

    public static SeverityCountsDto severityCounts(List<Finding> findings) {
        int[] counts = new int[Severity.values().length];
        findings.forEach(f -> counts[f.severity().ordinal()]++);
        return new SeverityCountsDto(counts[Severity.HIGH.ordinal()], counts[Severity.MEDIUM.ordinal()],
                counts[Severity.LOW.ordinal()], counts[Severity.ERROR.ordinal()]);
    }

    /** Findings per OWASP category, ordered by category id; findings without a category are left out. */
    public static List<OwaspCountDto> owaspCounts(List<Finding> findings) {
        Map<String, OwaspCountDto> counts = new LinkedHashMap<>();
        findings.stream().map(f -> owasp(f.owasp())).filter(o -> o != null)
                .sorted(Comparator.comparing(OwaspDto::id))
                .forEach(o -> counts.merge(o.id(), new OwaspCountDto(o.id(), o.name(), 1),
                        (a, b) -> new OwaspCountDto(a.id(), a.name(), a.count() + 1)));
        return new ArrayList<>(counts.values());
    }

    /** Parses "A03:2021 Injection" into id, name and owasp.org link. */
    public static OwaspDto owasp(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        String[] parts = category.trim().split("\\s+", 2);
        String id = parts[0];
        String name = parts.length > 1 ? parts[1] : id;
        return new OwaspDto(id, name, OWASP_URLS.getOrDefault(id, "https://owasp.org/Top10/"));
    }

    public static TargetDto target(TargetRegistry.TargetInfo t) {
        return new TargetDto(t.name(), t.description(), t.demo());
    }

    private static boolean contains(String text, String q) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(q);
    }
}
