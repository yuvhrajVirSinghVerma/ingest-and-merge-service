package com.memberrecord.service.merge;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.GoldenMemberRecord;
import com.memberrecord.domain.MemberSnapshot;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static com.memberrecord.service.merge.MergeTestFixtures.closing;
import static com.memberrecord.service.merge.MergeTestFixtures.snapshot;
import static org.assertj.core.api.Assertions.assertThat;

class CareGapResolverTest {

    private final GoldenRecordMerger merger = new GoldenRecordMerger();

    private GoldenMemberRecord merge(MemberSnapshot snapshot, ClaimEvent... claims) {
        return merger.merge(List.of(snapshot), List.of(claims)).orElseThrow();
    }

    @Test
    void aClaimReceivedAfterTheSnapshotClosesTheGap() {
        assertThat(merge(snapshot("2026-12-09").gaps(CareMeasure.COL_E, CareMeasure.CBP).build(),
                closing(CareMeasure.COL_E, "2026-12-12", "2026-12-13")).openGaps()).containsExactly(CareMeasure.CBP);
    }

    @Test
    void aServiceDoneBeforeTheSnapshotStillCountsWhenItsClaimArrivesLater() {
        assertThat(merge(snapshot("2026-12-09").gaps(CareMeasure.COL_E).build(),
                closing(CareMeasure.COL_E, "2026-11-05", "2026-12-14")).openGaps()).isEmpty();
    }

    @Test
    void screeningsStayClosedWhenALaterSnapshotDisagrees() {
        GoldenMemberRecord golden = merge(snapshot("2026-12-09").gaps(CareMeasure.COL_E).build(),
                closing(CareMeasure.COL_E, "2026-10-01", "2026-10-05"));

        assertThat(golden.openGaps()).isEmpty();
        assertThat(golden.issues()).contains(DataIssue.GAP_CONFLICT);
    }

    @Test
    void bloodPressureReopensWhenALaterSnapshotDisagrees() {
        GoldenMemberRecord golden = merge(snapshot("2026-12-09").gaps(CareMeasure.CBP).build(),
                closing(CareMeasure.CBP, "2026-10-01", "2026-10-05"));

        assertThat(golden.openGaps()).containsExactly(CareMeasure.CBP);
        assertThat(golden.issues()).contains(DataIssue.GAP_CONFLICT);
    }

    @Test
    void lastYearsClaimDoesNotCloseThisYearsGap() {
        assertThat(merge(snapshot("2026-12-09").gaps(CareMeasure.BCS_E).build(),
                closing(CareMeasure.BCS_E, "2025-12-30", "2026-12-20")).openGaps()).containsExactly(CareMeasure.BCS_E);
    }

    @Test
    void informationalClaimsChangeNothing() {
        ClaimEvent visit = new ClaimEvent("M-001", "visit", CareMeasure.CBP, LocalDate.parse("2026-12-10"),
                LocalDate.parse("2026-12-12"), false);
        assertThat(merge(snapshot("2026-12-09").gaps(CareMeasure.CBP).build(), visit).openGaps())
                .containsExactly(CareMeasure.CBP);
    }

    @Test
    void aGapTheNewestSnapshotDropsIsClosed() {
        GoldenMemberRecord golden = merger.merge(List.of(snapshot("2026-11-09").gaps(CareMeasure.COL_E, CareMeasure.CBP).build(),
                snapshot("2026-12-09").gaps(CareMeasure.CBP).build()), List.of()).orElseThrow();
        assertThat(golden.openGaps()).containsExactly(CareMeasure.CBP);
        assertThat(golden.gaps()).hasSize(2);
    }
}
