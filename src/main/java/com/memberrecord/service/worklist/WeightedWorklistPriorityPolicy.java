package com.memberrecord.service.worklist;

import com.memberrecord.domain.RiskLevel;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Adds points for risk, open gaps and time since the last contact, and says why. */
public final class WeightedWorklistPriorityPolicy implements WorklistPriorityPolicy {

    public record Weights(
            int riskVeryHigh,
            int riskHigh,
            int riskModerate,
            int riskLow,
            int perGap,
            int neverContacted,
            /** Last contact more than 30 days ago. */
            int staleContact,
            /** Last contact 8 to 30 days ago. */
            int recentContact) {
    }

    private final Weights w;

    public WeightedWorklistPriorityPolicy(Weights weights) {
        this.w = weights;
    }

    @Override
    public String version() {
        return "weighted-1:" + String.join("-", List.of(
                "" + w.riskVeryHigh, "" + w.riskHigh, "" + w.riskModerate, "" + w.riskLow,
                "" + w.perGap, "" + w.neverContacted, "" + w.staleContact, "" + w.recentContact));
    }

    @Override
    public Score score(WorklistCandidate c, LocalDate asOf) {
        List<String> reasons = new ArrayList<>();
        int points = riskPoints(c.riskLevel());
        reasons.add(c.riskLevel().label() + " risk");

        int gaps = c.openGaps().size();
        points += gaps * w.perGap;
        reasons.add(gaps == 1 ? "1 open gap" : gaps + " open gaps");

        points += contactPoints(c, asOf, reasons);
        return new Score(points, List.copyOf(reasons));
    }

    private int riskPoints(RiskLevel risk) {
        return switch (risk) {
            case VERY_HIGH -> w.riskVeryHigh;
            case HIGH -> w.riskHigh;
            case MODERATE -> w.riskModerate;
            case LOW -> w.riskLow;
        };
    }

    private int contactPoints(WorklistCandidate c, LocalDate asOf, List<String> reasons) {
        if (c.lastContactAt() == null) {
            reasons.add("Never contacted");
            return w.neverContacted;
        }
        long days = ChronoUnit.DAYS.between(c.lastContactAt().atZone(ZoneOffset.UTC).toLocalDate(), asOf);
        if (days < 0) {
            // Either an agent called after the worklist date, or the source date is wrong.
            // Both mean "do not rush to call again".
            reasons.add("Contacted after the worklist date");
            return 0;
        }
        reasons.add(days == 0 ? "Last contact today" : days == 1 ? "Last contact 1 day ago"
                : "Last contact " + days + " days ago");
        if (days > 30) {
            return w.staleContact;
        }
        return days >= 8 ? w.recentContact : 0;
    }
}
