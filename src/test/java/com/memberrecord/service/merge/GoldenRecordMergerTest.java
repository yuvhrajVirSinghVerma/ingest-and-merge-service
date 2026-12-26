package com.memberrecord.service.merge;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.GoldenMemberRecord;
import com.memberrecord.domain.MemberSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.memberrecord.service.merge.MergeTestFixtures.closing;
import static com.memberrecord.service.merge.MergeTestFixtures.snapshot;
import static org.assertj.core.api.Assertions.assertThat;

class GoldenRecordMergerTest {

    private final GoldenRecordMerger merger = new GoldenRecordMerger();

    private GoldenMemberRecord merge(MemberSnapshot... snapshots) {
        return merger.merge(List.of(snapshots), List.of()).orElseThrow();
    }

    @Test
    void theNewestSnapshotWinsWhateverTheOrder() {
        MemberSnapshot older = snapshot("2026-11-09").phone("+17135550100").build();
        MemberSnapshot newer = snapshot("2026-12-09").phone("+17135550199").build();

        assertThat(merge(older, newer).phone()).isEqualTo("+17135550199");
        assertThat(merge(newer, older)).isEqualTo(merge(older, newer));
    }

    @Test
    void everyOrderOfTheSameEventsGivesTheSameRecord() {
        List<MemberSnapshot> snapshots = new ArrayList<>(List.of(
                snapshot("2026-10-09").phone("+17135550100").contact("2026-10-01T10:00:00Z", ContactOutcome.REACHED).build(),
                snapshot("2026-11-09").phone(null).gaps(CareMeasure.COL_E, CareMeasure.CBP).build(),
                snapshot("2026-12-09").phone("+17135550199").careManager(null).build(),
                snapshot("2026-12-09").phone("+17135550177").doNotContact().build(),
                snapshot("2026-12-01").contact("2026-11-20T10:00:00Z", ContactOutcome.VOICEMAIL).build()));
        List<ClaimEvent> claims = new ArrayList<>(List.of(
                closing(CareMeasure.COL_E, "2026-11-01", "2026-11-05"),
                closing(CareMeasure.CBP, "2026-12-10", "2026-12-12"),
                closing(CareMeasure.COL_E, "2026-12-01", "2026-12-20")));
        GoldenMemberRecord expected = merger.merge(snapshots, claims).orElseThrow();

        Random random = new Random(7);
        for (int i = 0; i < 200; i++) {
            Collections.shuffle(snapshots, random);
            Collections.shuffle(claims, random);
            assertThat(merger.merge(snapshots, claims)).contains(expected);
        }
    }

    @Test
    void aBlankNeverErasesAKnownValue() {
        GoldenMemberRecord golden = merge(
                snapshot("2026-11-09").phone("+17135550100").careManager("Ito M.").build(),
                snapshot("2026-12-09").phone(null).careManager(null).build());

        assertThat(golden.phone()).isEqualTo("+17135550100");
        assertThat(golden.careManager()).isEqualTo("Ito M.");
        assertThat(golden.snapshotDate()).isEqualTo(LocalDate.parse("2026-12-09"));
    }

    @Test
    void theSaferRecordWinsWhenTwoShareADate() {
        MemberSnapshot call = snapshot("2026-12-09").phone("+17135550100").build();
        MemberSnapshot doNotCall = snapshot("2026-12-09").phone("+17135550199").doNotContact().build();

        assertThat(merge(call, doNotCall).doNotContact()).isTrue();
        assertThat(merge(doNotCall, call).doNotContact()).isTrue();
    }

    @Test
    void aNewerSnapshotCanLiftAnOptOut() {
        assertThat(merge(snapshot("2026-11-09").doNotContact().build(), snapshot("2026-12-09").build())
                .doNotContact()).isFalse();
    }

    @Test
    void aDeathReportIsNotErasedByABlank() {
        assertThat(merge(snapshot("2026-11-09").deceased("2026-11-01").build(), snapshot("2026-12-09").build())
                .deceasedDate()).isEqualTo(LocalDate.parse("2026-11-01"));
    }

    @Test
    void twoBirthYearsUnderOneKeyNeedAReview() {
        GoldenMemberRecord golden = merge(snapshot("2026-11-09").birthYear(1960).build(),
                snapshot("2026-12-09").birthYear(1985).build());

        assertThat(golden.needsReview()).isTrue();
        assertThat(golden.issues()).contains(DataIssue.IDENTITY_CONFLICT);
    }

    @Test
    void contactsMergeByWhenTheyHappened() {
        GoldenMemberRecord golden = merge(
                snapshot("2026-12-09").contact("2026-10-01T10:00:00Z", ContactOutcome.VOICEMAIL).build(),
                snapshot("2026-12-01").contact("2026-11-20T10:00:00Z", ContactOutcome.REACHED).build());

        assertThat(golden.lastContactAt()).isEqualTo(Instant.parse("2026-11-20T10:00:00Z"));
        assertThat(golden.lastContactOutcome()).isEqualTo(ContactOutcome.REACHED);
    }

    @Test
    void aCorrectedExportReplacesAnImpossibleContactDate() {
        MemberSnapshot wrong = snapshot("2026-12-01").contact("2026-12-30T06:00:00Z", ContactOutcome.NO_ANSWER)
                .issue(DataIssue.CONTACT_AFTER_SNAPSHOT).build();
        MemberSnapshot corrected = snapshot("2026-12-09").contact("2026-11-30T06:00:00Z", ContactOutcome.NO_ANSWER)
                .build();

        assertThat(merge(wrong, corrected).lastContactAt()).isEqualTo(Instant.parse("2026-11-30T06:00:00Z"));
    }

    @Test
    void remembersWhenThePhoneChanged() {
        MemberSnapshot first = snapshot("2026-10-09").phone("+17135550100").build();
        MemberSnapshot changed = snapshot("2026-11-09").phone("+17135550199").build();
        MemberSnapshot same = snapshot("2026-12-09").phone("+17135550199").build();

        assertThat(merge(first).phoneChangedOn()).isNull();
        assertThat(merge(same, first, changed).phoneChangedOn()).isEqualTo(LocalDate.parse("2026-11-09"));
    }

    @Test
    void claimsAloneMakeNoMember() {
        assertThat(merger.merge(List.of(), List.of(closing(CareMeasure.CBP, "2026-12-01", "2026-12-02")))).isEmpty();
    }
}
