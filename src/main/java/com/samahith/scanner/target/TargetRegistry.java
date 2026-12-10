package com.samahith.scanner.target;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import com.samahith.scanner.config.ScannerProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * The allow-list of scan targets. Nothing outside this list can be scanned.
 */
@Component
public class TargetRegistry {

    /** Path of the built-in demo site. */
    public static final String DEMO_PATH = "/demo/";

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");

    private final Map<String, ScannerProperties.Target> targets = new LinkedHashMap<>();
    private final Environment environment;

    public TargetRegistry(ScannerProperties properties, Environment environment) {
        this.environment = environment;
        for (ScannerProperties.Target target : properties.targets()) {
            validate(target);
            if (targets.putIfAbsent(target.name(), target) != null) {
                throw new IllegalStateException("Duplicate scanner target name: " + target.name());
            }
        }
    }

    private static void validate(ScannerProperties.Target target) {
        if (target.name() == null || !NAME.matcher(target.name()).matches()) {
            throw new IllegalStateException("Invalid scanner target name: " + target.name());
        }
        if (target.demo()) {
            return;
        }
        if (target.url() == null || target.url().isBlank()) {
            throw new IllegalStateException("Scanner target '" + target.name() + "' needs a url");
        }
        URI uri = URI.create(target.url());
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme) || uri.getHost() == null) {
            throw new IllegalStateException("Scanner target '" + target.name() + "' must be an http(s) URL");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalStateException("Scanner target '" + target.name() + "' must not embed credentials in its URL");
        }
    }

    /** Targets in configuration order, for the UI and API. */
    public List<TargetInfo> list() {
        return targets.values().stream()
                .map(t -> new TargetInfo(t.name(), t.description(), t.demo() ? DEMO_PATH : t.url(), t.auth(), t.demo()))
                .toList();
    }

    /** Resolves a target by exact name, or empty when it is not on the allow-list. */
    public Optional<ScanTarget> resolve(String name) {
        if (name == null) {
            return Optional.empty();
        }
        ScannerProperties.Target t = targets.get(name);
        if (t == null) {
            return Optional.empty();
        }
        URI base = t.demo() ? demoBaseUri() : URI.create(t.url());
        return Optional.of(new ScanTarget(t.name(), base, t.auth(), t.demo(), t.username(), t.password(), t.excludePaths()));
    }

    /** The demo site as this application itself serves it, always over loopback. */
    URI demoBaseUri() {
        String port = environment.getProperty("local.server.port",
                environment.getProperty("server.port", "8080"));
        return URI.create("http://127.0.0.1:" + Integer.parseInt(port) + DEMO_PATH);
    }

    /** A configured target without its credentials. Its URL is for server-side use only. */
    public record TargetInfo(String name, String description, String url, AuthType auth, boolean demo) {
    }
}
