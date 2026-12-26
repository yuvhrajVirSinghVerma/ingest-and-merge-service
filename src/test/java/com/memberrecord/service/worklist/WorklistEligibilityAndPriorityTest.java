package com.memberrecord.service.worklist;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.RiskLevel;
import com.memberrecord.domain.WorklistStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WorklistEligibilityAndPriorityTest {

    private static final LocalDate AS_OF = LocalDate.parse("2026-12-15");

    private final ContactEligibilityRules rules = new ContactEligibilityRules();
    private final WorklistPriorityPolicy policy =
            new WeightedWorklistPriorityPolicy(new WeightedWorklistPriorityPolicy.Weights(40, 30, 20, 10, 10, 20, 15, 10));

    private static WorklistCandidate candidate(RiskLevel risk, List<CareMeasure> gaps, String contactAt, ContactOutcome outcome) {
        return new WorklistCandidate("M-001", risk, gaps, "Ito M.", true, null, true, false, false, false, false,
                contactAt == null ? null : Instant.parse(contactAt), outcome);
    }

    private static WorklistCandidate blocked(boolean hasPhone, boolean phoneAllowed, boolean doNotContact, boolean optedOut,
                                     boolean deceased, boolean needsReview) {
        return new WorklistCandidate("M-001", RiskLevel.VERY_HIGH, List.of(CareMeasure.CBP), "Ito M.", hasPhone, null,
                phoneAllowed, doNotContact, optedOut, deceased, needsReview, null, null);
    }

    private int points(WorklistCandidate c) {
        return policy.score(c, AS_OF).points();
    }

    @Test
    void safetyRulesDecideWhoCanBeCalled() {
        assertThat(rules.check(blocked(true, true, false, false, false, false)).status())
                .isEqualTo(WorklistStatus.CALLABLE);
        assertThat(rules.check(blocked(true, true, true, false, false, false)).reason()).isEqualTo("DO_NOT_CONTACT");
        assertThat(rules.check(blocked(true, true, false, true, false, false)).reason()).isEqualTo("OPTED_OUT");
        assertThat(rules.check(blocked(true, false, false, false, false, false)).reason())
                .isEqualTo("PHONE_NOT_ALLOWED");
        assertThat(rules.check(blocked(true, true, false, false, true, false)).reason()).isEqualTo("DECEASED");
        assertThat(rules.check(blocked(false, true, false, false, false, false)).status())
                .isEqualTo(WorklistStatus.NEEDS_CONTACT_INFO);
        assertThat(rules.check(blocked(true, true, false, false, false, true)).status())
                .isEqualTo(WorklistStatus.NEEDS_REVIEW);
    }

    @Test
    void anOptOutBeatsEveryOtherReason() {
        assertThat(rules.check(blocked(false, true, true, false, false, true)).status())
                .isEqualTo(WorklistStatus.EXCLUDED);
    }

    @Test
    void aMemberWithNoOpenGapIsNotCalled() {
        assertThat(rules.check(candidate(RiskLevel.HIGH, List.of(), null, null)).reason()).isEqualTo("NO_OPEN_GAPS");
    }

    @Test
    void aWrongNumberBlocksCallsUntilANewNumberArrives() {
        Instant failedCall = Instant.parse("2026-11-01T10:00:00Z");
        WorklistCandidate sameNumber = candidate(RiskLevel.HIGH, List.of(CareMeasure.CBP), failedCall.toString(),
                ContactOutcome.WRONG_NUMBER);
        WorklistCandidate newNumber = new WorklistCandidate("M-001", RiskLevel.HIGH, List.of(CareMeasure.CBP), "Ito M.", true,
                LocalDate.parse("2026-12-09"), true, false, false, false, false, failedCall,
                ContactOutcome.WRONG_NUMBER);

        assertThat(rules.check(sameNumber).reason()).isEqualTo("WRONG_NUMBER");
        assertThat(rules.check(newNumber).status()).isEqualTo(WorklistStatus.CALLABLE);
    }

    @Test
    void addsRiskGapsAndTimeSinceContact() {
        WorklistPriorityPolicy.Score score = policy.score(candidate(RiskLevel.MODERATE, List.of(CareMeasure.CBP, CareMeasure.COL_E),
                "2026-11-30T22:28:00Z", ContactOutcome.NO_ANSWER), AS_OF);

        assertThat(score.points()).isEqualTo(20 + 20 + 10);
        assertThat(score.reasons()).containsExactly("Moderate risk", "2 open gaps", "Last contact 15 days ago");
    }

    @Test
    void contactBandsHaveExactEdges() {
        List<CareMeasure> gap = List.of(CareMeasure.CBP);
        int base = 10 + 10;
        assertThat(points(candidate(RiskLevel.LOW, gap, null, null))).isEqualTo(base + 20);
        assertThat(points(candidate(RiskLevel.LOW, gap, "2026-11-14T12:00:00Z", null))).isEqualTo(base + 15);
        assertThat(points(candidate(RiskLevel.LOW, gap, "2026-11-15T12:00:00Z", null))).isEqualTo(base + 10);
        assertThat(points(candidate(RiskLevel.LOW, gap, "2026-12-07T12:00:00Z", null))).isEqualTo(base + 10);
        assertThat(points(candidate(RiskLevel.LOW, gap, "2026-12-08T12:00:00Z", null))).isEqualTo(base);
    }

    @Test
    void aContactAfterTheWorklistDateIsNotTreatedAsNeverContacted() {
        assertThat(points(candidate(RiskLevel.LOW, List.of(CareMeasure.CBP), "2026-12-18T06:00:00Z", null)))
                .isEqualTo(20);
    }

    @Test
    void changingAWeightChangesTheVersion() {
        WorklistPriorityPolicy other =
                new WeightedWorklistPriorityPolicy(new WeightedWorklistPriorityPolicy.Weights(50, 30, 20, 10, 10, 20, 15, 10));
        assertThat(other.version()).isNotEqualTo(policy.version());
    }
}
