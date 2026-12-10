package com.samahith.scanner.web;

import java.net.URI;

import com.samahith.scanner.config.ScannerProperties;
import com.samahith.scanner.scan.ScanExceptions;
import com.samahith.scanner.scan.ScanReport;
import com.samahith.scanner.scan.ScanService;
import com.samahith.scanner.scan.ScanStore;
import com.samahith.scanner.target.TargetRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Browser UI: pick a configured target from a dropdown and scan it.
 */
@Controller
public class UiController {

    private final ScanService scanService;
    private final ScanStore store;
    private final TargetRegistry targets;
    private final ScannerProperties properties;
    private final ClientIpResolver clientIp;

    public UiController(ScanService scanService, ScanStore store, TargetRegistry targets,
                        ScannerProperties properties, ClientIpResolver clientIp) {
        this.scanService = scanService;
        this.store = store;
        this.targets = targets;
        this.properties = properties;
        this.clientIp = clientIp;
    }

    @GetMapping("/")
    public String index(Model model) {
        return render(model, null);
    }

    @PostMapping("/scans")
    public String scan(@RequestParam(name = "targetName", defaultValue = "") String targetName,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        if (!isSameOrigin(request)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            return render(model, "Cross-site scan requests are not allowed.");
        }
        try {
            ScanReport report = scanService.scan(targetName, clientIp.resolve(request));
            return "redirect:/api/scans/" + report.id() + "/report";
        } catch (ScanExceptions.UnknownTargetException e) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            return render(model, e.getMessage());
        } catch (ScanExceptions.RateLimitedException e) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Long.toString(e.retryAfterSeconds()));
            return render(model, e.getMessage());
        } catch (ScanExceptions.ScannerBusyException e) {
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            return render(model, e.getMessage());
        }
    }

    private String render(Model model, String error) {
        model.addAttribute("targets", targets.list());
        model.addAttribute("scans", store.recent().stream().map(ScanReport::toSummary).toList());
        model.addAttribute("maxPages", properties.maxPages());
        model.addAttribute("rateLimit", properties.rateLimit().maxScans());
        model.addAttribute("rateWindow", properties.rateLimit().window().toMinutes());
        model.addAttribute("error", error);
        return "index";
    }

    /**
     * The form has no CSRF token (the app has no sessions), so cross-site posts are refused by
     * checking that the Origin header, when the browser sends one, names this host.
     */
    static boolean isSameOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null) {
            return true;
        }
        try {
            URI uri = URI.create(origin);
            String host = request.getHeader("Host");
            String originHost = uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
            return host != null && (host.equalsIgnoreCase(originHost) || host.equalsIgnoreCase(uri.getHost()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
