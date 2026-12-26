package com.memberrecord.service.worklist;

import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.WorklistStatus;

import java.time.ZoneOffset;

/**
 * Safety rules that run before any scoring. They are kept apart from the priority policy so
 * that changing how members are ranked can never put an opted-out member on a call list.
 */
public final class ContactEligibilityRules {

    public record Eligibility(WorklistStatus status, String reason) {
    }

    public Eligibility check(WorklistCandidate c) {
        if (c.deceased()) {
            return excluded("DECEASED");
        }
        if (c.doNotContact()) {
            return excluded("DO_NOT_CONTACT");
        }
        if (c.optedOut()) {
            return excluded("OPTED_OUT");
        }
        if (!c.phoneAllowed()) {
            return excluded("PHONE_NOT_ALLOWED");
        }
        if (c.openGaps().isEmpty()) {
            return excluded("NO_OPEN_GAPS");
        }
        if (c.needsReview()) {
            return new Eligibility(WorklistStatus.NEEDS_REVIEW, "IDENTITY_CONFLICT");
        }
        if (!c.hasPhone()) {
            return new Eligibility(WorklistStatus.NEEDS_CONTACT_INFO, "NO_USABLE_PHONE");
        }
        if (isStillWrongNumber(c)) {
            return new Eligibility(WorklistStatus.NEEDS_CONTACT_INFO, "WRONG_NUMBER");
        }
        return new Eligibility(WorklistStatus.CALLABLE, null);
    }

    /** A new number that arrives after the failed call makes the member callable again. */
    private static boolean isStillWrongNumber(WorklistCandidate c) {
        if (c.lastContactOutcome() != ContactOutcome.WRONG_NUMBER) {
            return false;
        }
        boolean replacedSince = c.phoneChangedOn() != null
                && c.lastContactAt() != null
                && c.lastContactAt().isBefore(c.phoneChangedOn().atStartOfDay(ZoneOffset.UTC).toInstant());
        return !replacedSince;
    }

    private static Eligibility excluded(String reason) {
        return new Eligibility(WorklistStatus.EXCLUDED, reason);
    }
}
