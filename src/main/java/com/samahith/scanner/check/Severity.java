package com.samahith.scanner.check;

import com.fasterxml.jackson.annotation.JsonValue;

/** Finding severity, most severe first. */
public enum Severity {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low"),
    ERROR("Error");

    private final String label;

    Severity(String label) {
        this.label = label;
    }

    @JsonValue
    public String label() {
        return label;
    }

    /** CSS class used by the report. */
    public String cssClass() {
        return "sev-" + name().toLowerCase(java.util.Locale.ROOT);
    }
}
