package com.memberrecord.service.worklist;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.RiskLevel;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What the ranking rules need to know. Contact fields already include outcomes from agents. */
public record WorklistCandidate(
        String memberKey,
        RiskLevel riskLevel,
        List<CareMeasure> openGaps,
        String careManager,
        boolean hasPhone,
        LocalDate phoneChangedOn,
        boolean phoneAllowed,
        boolean doNotContact,
        boolean optedOut,
        boolean deceased,
        boolean needsReview,
        Instant lastContactAt,
        ContactOutcome lastContactOutcome) {
}
