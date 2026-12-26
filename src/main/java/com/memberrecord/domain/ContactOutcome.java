package com.memberrecord.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum ContactOutcome {
    REACHED, VOICEMAIL, NO_ANSWER, WRONG_NUMBER,
    /** The member asked us to stop calling. Only agents send this one; it blocks calls at once. */
    OPTED_OUT;

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<ContactOutcome> fromCode(String code) {
        return Arrays.stream(values()).filter(o -> o.code().equals(code)).findFirst();
    }
}
