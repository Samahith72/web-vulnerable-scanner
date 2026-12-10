package com.samahith.scanner.scan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.samahith.scanner.config.ScannerProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Keeps the most recent scans in memory; older ones are dropped. Nothing is persisted.
 */
@Component
public class ScanStore {

    private final Map<UUID, ScanReport> reports;

    @Autowired
    public ScanStore(ScannerProperties properties) {
        this(properties.retainedScans());
    }

    public ScanStore(int capacity) {
        this.reports = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<UUID, ScanReport> eldest) {
                return size() > capacity;
            }
        };
    }

    public synchronized void save(ScanReport report) {
        reports.put(report.id(), report);
    }

    public synchronized Optional<ScanReport> find(UUID id) {
        return Optional.ofNullable(reports.get(id));
    }

    /** Newest first. */
    public synchronized List<ScanReport> recent() {
        List<ScanReport> list = new ArrayList<>(reports.values());
        Collections.reverse(list);
        return list;
    }
}
