package com.samahith.scanner.report;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.samahith.scanner.check.Severity;
import com.samahith.scanner.scan.ScanReport;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Renders a {@link ScanReport} as an HTML page with the {@code report.html} template.
 *
 * <p>The template only uses {@code th:text}, which HTML-escapes, so text taken from a
 * scanned site (such as a reflected XSS payload) shows as text and never runs.
 */
@Component
public class ReportRenderer {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'")
            .withZone(ZoneOffset.UTC);

    private final ITemplateEngine templateEngine;

    public ReportRenderer(ITemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    /** A renderer outside Spring, reading templates from the classpath (used by tests). */
    public static ReportRenderer standalone() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return new ReportRenderer(engine);
    }

    /** One tile of the summary dashboard. */
    public record SeverityCount(String label, String cssClass, int count) {
    }

    public String render(ScanReport report) {
        Context context = new Context();
        context.setVariable("report", report);
        context.setVariable("scanTime", TIME.format(report.startedAt()));
        context.setVariable("counts", counts(report));
        return templateEngine.process("report", context);
    }

    static List<SeverityCount> counts(ScanReport report) {
        return java.util.Arrays.stream(Severity.values())
                .map(s -> new SeverityCount(s.label(), s.cssClass(), report.summary().getOrDefault(s.label(), 0)))
                .toList();
    }
}
