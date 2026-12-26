package com.memberrecord.domain;

import java.time.LocalDate;

/** Current state of one gap, with the evidence that decided it. */
public record CareGap(CareMeasure measure, Status status, Evidence evidence, LocalDate evidenceDate) {

    public enum Status { OPEN, CLOSED }

    public enum Evidence { MEMBER_SNAPSHOT, CLAIM }

    public boolean isOpen() {
        return status == Status.OPEN;
    }
}
