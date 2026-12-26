package com.memberrecord.domain;

import java.time.LocalDate;

/** {@code measure} is null for informational claims, which change nothing. */
public record ClaimEvent(
        String memberKey,
        String contentHash,
        CareMeasure measure,
        LocalDate serviceDate,
        LocalDate receivedDate,
        boolean closesGap) implements SourceEvent {

    @Override
    public LocalDate eventDate() {
        return receivedDate;
    }
}
