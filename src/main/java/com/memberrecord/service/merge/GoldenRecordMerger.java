package com.memberrecord.service.merge;

import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.GoldenMemberRecord;
import com.memberrecord.domain.MemberSnapshot;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Builds a golden record from everything we know about one member.
 *
 * <p>This is a pure function: no clock, no database, and no dependence on the order of its
 * inputs. That is what makes late files, replays and rebuilds safe.
 */
public final class GoldenRecordMerger {

    /** Newest first. On the same date the safer record wins, then the hash settles exact ties. */
    static final Comparator<MemberSnapshot> NEWEST_FIRST = Comparator
            .comparing(MemberSnapshot::eventDate, Comparator.reverseOrder())
            .thenComparing(s -> !s.doNotContact())
            .thenComparing(s -> s.deceasedDate() == null)
            .thenComparing(MemberSnapshot::phoneAllowed)
            .thenComparing(MemberSnapshot::contentHash);

    private final CareGapResolver gapResolver = new CareGapResolver();

    /** Empty when only claims have arrived so far; they are applied once the member appears. */
    public Optional<GoldenMemberRecord> merge(List<MemberSnapshot> snapshots, List<ClaimEvent> claims) {
        if (snapshots.isEmpty()) {
            return Optional.empty();
        }
        List<MemberSnapshot> ordered = snapshots.stream().sorted(NEWEST_FIRST).toList();
        MemberSnapshot latest = ordered.get(0);
        MemberSnapshot contact = latestContact(ordered);
        CareGapResolver.Resolution gaps = gapResolver.resolve(ordered, claims);
        boolean identityConflict = hasIdentityConflict(ordered);

        Set<DataIssue> issues = EnumSet.noneOf(DataIssue.class);
        issues.addAll(latest.issues());
        if (gaps.conflict()) {
            issues.add(DataIssue.GAP_CONFLICT);
        }
        if (identityConflict) {
            issues.add(DataIssue.IDENTITY_CONFLICT);
        }

        return Optional.of(new GoldenMemberRecord(
                latest.memberKey(),
                latest.firstName(),
                latest.lastName(),
                newestValue(ordered, MemberSnapshot::sex),
                newestValue(ordered, MemberSnapshot::birthYear),
                newestValue(ordered, MemberSnapshot::preferredLanguage),
                newestValue(ordered, MemberSnapshot::phone),
                phoneChangedOn(ordered),
                newestValue(ordered, MemberSnapshot::careManager),
                latest.riskLevel(),
                contact == null ? null : contact.lastContactAt(),
                contact == null ? null : contact.lastContactOutcome(),
                latest.phoneAllowed(),
                latest.smsAllowed(),
                latest.doNotContact(),
                newestValue(ordered, MemberSnapshot::deceasedDate),
                identityConflict,
                List.copyOf(issues),
                latest.eventDate(),
                gaps.gaps()));
    }

    /** A blank in a newer export never erases a value we already had. */
    private static <T> T newestValue(List<MemberSnapshot> ordered, Function<MemberSnapshot, T> field) {
        return ordered.stream().map(field).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** One key with two birth years may be two people. Mixing them up is the worst outcome. */
    private static boolean hasIdentityConflict(List<MemberSnapshot> ordered) {
        return ordered.stream().map(MemberSnapshot::birthYear).filter(Objects::nonNull).distinct().count() > 1;
    }

    /**
     * Contacts are merged by when they happened. A contact dated after its own export is only
     * used when the newest export reports it, so a corrected export can replace it.
     */
    private static MemberSnapshot latestContact(List<MemberSnapshot> ordered) {
        List<MemberSnapshot> withContact = ordered.stream().filter(s -> s.lastContactAt() != null).toList();
        if (withContact.isEmpty()) {
            return null;
        }
        MemberSnapshot newest = withContact.get(0);
        if (newest.contactIsAfterSnapshot()) {
            return newest;
        }
        return withContact.stream()
                .filter(s -> !s.contactIsAfterSnapshot())
                .max(Comparator.comparing(MemberSnapshot::lastContactAt)
                        .thenComparing(s -> s.lastContactOutcome() == null ? "" : s.lastContactOutcome().code()))
                .orElse(newest);
    }

    /** When the current number replaced a different one, or null if it never changed. */
    private static LocalDate phoneChangedOn(List<MemberSnapshot> ordered) {
        String current = null;
        LocalDate since = null;
        for (MemberSnapshot snapshot : ordered) {
            if (snapshot.phone() == null) {
                continue;
            }
            if (current == null) {
                current = snapshot.phone();
            }
            if (!current.equals(snapshot.phone())) {
                return since;
            }
            since = snapshot.eventDate();
        }
        return null;
    }
}
