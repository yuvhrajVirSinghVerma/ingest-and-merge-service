package com.memberrecord.dto;

import com.memberrecord.entity.ContactOutcomeEvent;

import java.time.Instant;
import java.util.UUID;

/** {@code replayed} is true when this request had already been saved. */
public record ContactOutcomeResponse(UUID outcomeId, String memberKey, String outcome, Instant occurredAt,
                                     Instant recordedAt, boolean replayed) {

    public static ContactOutcomeResponse of(ContactOutcomeEvent event, boolean replayed) {
        return new ContactOutcomeResponse(event.getOutcomeId(), event.getMemberKey(), event.getOutcome().code(),
                event.getOccurredAt(), event.getRecordedAt(), replayed);
    }
}
