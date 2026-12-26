package com.memberrecord.domain;

import java.util.Locale;

public enum FeedType {
    MEMBERS, CLAIMS;

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
