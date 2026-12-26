package com.memberrecord.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

/** One member as one export described them. {@code phone} is null when it cannot be dialled. */
public record MemberSnapshot(
        String memberKey,
        LocalDate eventDate,
        String contentHash,
        String firstName,
        String lastName,
        String sex,
        Integer birthYear,
        String preferredLanguage,
        String phone,
        String careManager,
        RiskLevel riskLevel,
        Set<CareMeasure> openGaps,
        Instant lastContactAt,
        ContactOutcome lastContactOutcome,
        boolean phoneAllowed,
        boolean smsAllowed,
        boolean doNotContact,
        LocalDate deceasedDate,
        Set<DataIssue> issues) implements SourceEvent {

    /** The export claims a contact that happened after the export was taken. */
    public boolean contactIsAfterSnapshot() {
        return issues.contains(DataIssue.CONTACT_AFTER_SNAPSHOT);
    }
}
