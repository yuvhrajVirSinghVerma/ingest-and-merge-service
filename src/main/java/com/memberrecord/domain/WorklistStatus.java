package com.memberrecord.domain;

import java.util.Locale;

public enum WorklistStatus {
    CALLABLE, NEEDS_CONTACT_INFO, NEEDS_REVIEW, EXCLUDED;

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
