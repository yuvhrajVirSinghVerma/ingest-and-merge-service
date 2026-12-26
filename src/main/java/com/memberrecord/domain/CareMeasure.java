package com.memberrecord.domain;

import java.util.Arrays;
import java.util.Optional;

/** Care gaps this service supports. */
public enum CareMeasure {
    COL_E("COL-E", true),
    BCS_E("BCS-E", true),
    CBP("CBP", false);

    private final String code;
    private final boolean staysClosed;

    CareMeasure(String code, boolean staysClosed) {
        this.code = code;
        this.staysClosed = staysClosed;
    }

    public String code() {
        return code;
    }

    /**
     * A screening that was done stays done for the measure year. Blood pressure can drift
     * out of control again, so a later snapshot may reopen it.
     */
    public boolean staysClosed() {
        return staysClosed;
    }

    public static Optional<CareMeasure> fromCode(String code) {
        return Arrays.stream(values()).filter(m -> m.code.equals(code)).findFirst();
    }
}
