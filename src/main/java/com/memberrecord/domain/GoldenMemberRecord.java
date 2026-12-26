package com.memberrecord.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** The one trusted record for a member. */
public record GoldenMemberRecord(
        String memberKey,
        String firstName,
        String lastName,
        String sex,
        Integer birthYear,
        String preferredLanguage,
        String phone,
        LocalDate phoneChangedOn,
        String careManager,
        RiskLevel riskLevel,
        Instant lastContactAt,
        ContactOutcome lastContactOutcome,
        boolean phoneAllowed,
        boolean smsAllowed,
        boolean doNotContact,
        LocalDate deceasedDate,
        boolean needsReview,
        List<DataIssue> issues,
        LocalDate snapshotDate,
        List<CareGap> gaps) {

    public List<CareMeasure> openGaps() {
        return gaps.stream().filter(CareGap::isOpen).map(CareGap::measure).toList();
    }
}
