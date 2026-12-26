package com.memberrecord.service.merge;

import com.memberrecord.domain.CareGap.Evidence;
import com.memberrecord.domain.CareGap.Status;
import com.memberrecord.domain.CareGap;
import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.MemberSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Decides whether each gap is open, from the newest snapshot and the claims.
 *
 * <ul>
 *   <li>A closing claim beats any snapshot taken on or before the day the claim was received,
 *       because that snapshot could not have known about it.</li>
 *   <li>If a later snapshot still lists the gap, the two sources disagree. We flag it, keep
 *       screenings closed and reopen blood pressure control.</li>
 * </ul>
 */
final class CareGapResolver {

    private static final Comparator<ClaimEvent> NEWEST_CLAIM = Comparator
            .comparing(ClaimEvent::receivedDate)
            .thenComparing(ClaimEvent::serviceDate)
            .thenComparing(ClaimEvent::contentHash);

    record Resolution(List<CareGap> gaps, boolean conflict) {
    }

    Resolution resolve(List<MemberSnapshot> newestFirst, List<ClaimEvent> claims) {
        MemberSnapshot latest = newestFirst.get(0);
        List<CareGap> gaps = new ArrayList<>();
        boolean conflict = false;

        for (CareMeasure measure : CareMeasure.values()) {
            boolean listedNow = latest.openGaps().contains(measure);
            boolean listedEver = newestFirst.stream().anyMatch(s -> s.openGaps().contains(measure));
            Optional<ClaimEvent> claim = closingClaim(claims, measure, latest.eventDate().getYear());

            if (claim.isEmpty()) {
                if (listedEver) {
                    gaps.add(new CareGap(measure, listedNow ? Status.OPEN : Status.CLOSED,
                            Evidence.MEMBER_SNAPSHOT, latest.eventDate()));
                }
                continue;
            }

            boolean snapshotIsNewer = claim.get().receivedDate().isBefore(latest.eventDate());
            boolean disagree = listedNow && snapshotIsNewer;
            conflict |= disagree;
            if (disagree && !measure.staysClosed()) {
                gaps.add(new CareGap(measure, Status.OPEN, Evidence.MEMBER_SNAPSHOT, latest.eventDate()));
            } else {
                gaps.add(new CareGap(measure, Status.CLOSED, Evidence.CLAIM, claim.get().serviceDate()));
            }
        }
        return new Resolution(List.copyOf(gaps), conflict);
    }

    private static Optional<ClaimEvent> closingClaim(List<ClaimEvent> claims, CareMeasure measure, int measureYear) {
        return claims.stream()
                .filter(ClaimEvent::closesGap)
                .filter(c -> c.measure() == measure)
                .filter(c -> c.serviceDate().getYear() == measureYear)
                .max(NEWEST_CLAIM);
    }
}
