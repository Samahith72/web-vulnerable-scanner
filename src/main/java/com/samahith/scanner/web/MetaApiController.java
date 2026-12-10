package com.samahith.scanner.web;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import com.samahith.scanner.ScannerApplication;
import com.samahith.scanner.config.ScannerProperties;
import com.samahith.scanner.scan.ScanProfile;
import com.samahith.scanner.scan.ScanStore;
import com.samahith.scanner.target.TargetRegistry;
import com.samahith.scanner.web.dto.DtoMapper;
import com.samahith.scanner.web.dto.MetaDto;
import com.samahith.scanner.web.dto.TargetDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Targets and instance information. */
@RestController
@RequestMapping("/api")
public class MetaApiController {

    private final TargetRegistry targets;
    private final ScanStore store;
    private final ScannerProperties properties;
    private final Instant startedAt = Instant.now();

    public MetaApiController(TargetRegistry targets, ScanStore store, ScannerProperties properties) {
        this.targets = targets;
        this.store = store;
        this.properties = properties;
    }

    /** Configured targets: name, description and whether it is the demo. Never URLs or credentials. */
    @GetMapping("/targets")
    public List<TargetDto> targets() {
        return targets.list().stream().map(DtoMapper::target).toList();
    }

    @GetMapping("/meta")
    public MetaDto meta() {
        return new MetaDto(ScannerApplication.VERSION, startedAt,
                Duration.between(startedAt, Instant.now()).toSeconds(), store.size(), store.capacity(),
                properties.maxPages(),
                new MetaDto.RateLimitDto(properties.rateLimit().maxScans(),
                        properties.rateLimit().window().toSeconds()),
                Arrays.stream(ScanProfile.values())
                        .map(p -> new MetaDto.ProfileDto(p.name(), p.available())).toList());
    }
}
