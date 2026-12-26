package com.memberrecord.domain;

import java.util.Arrays;
import java.util.Optional;

public enum RiskLevel {
    LOW("Low"), MODERATE("Moderate"), HIGH("High"), VERY_HIGH("Very High");

    private final String label;

    RiskLevel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Optional<RiskLevel> fromLabel(String label) {
        return Arrays.stream(values()).filter(r -> r.label.equalsIgnoreCase(label)).findFirst();
    }
}
