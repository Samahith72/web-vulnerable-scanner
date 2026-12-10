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
 * Keeps the most recent scans in memory, oldest dropped first. Nothing is persisted, so
 * history resets when the application restarts.
 */
@Component
public class ScanStore {

    private final int capacity;
    private final Map<UUID, ScanRun> runs;

    @Autowired
    public ScanStore(ScannerProperties properties) {
        this(properties.retainedScans());
    }

    public ScanStore(int capacity) {
        this.capacity = capacity;
        this.runs = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<UUID, ScanRun> eldest) {
                return size() > capacity;
            }
        };
    }

    public synchronized void save(ScanRun run) {
        runs.put(run.id(), run);
    }

    public synchronized Optional<ScanRun> find(UUID id) {
        return Optional.ofNullable(runs.get(id));
    }

    /** Newest first. */
    public synchronized List<ScanRun> recent() {
        List<ScanRun> list = new ArrayList<>(runs.values());
        Collections.reverse(list);
        return list;
    }

    public synchronized int size() {
        return runs.size();
    }

    public int capacity() {
        return capacity;
    }
}
