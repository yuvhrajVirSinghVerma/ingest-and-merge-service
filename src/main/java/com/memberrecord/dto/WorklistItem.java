package com.memberrecord.dto;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.WorklistStatus;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.WorklistEntry;

import java.time.Instant;
import java.util.List;

/** One person to call. The phone is only present when a call is allowed. */
public record WorklistItem(
        long rank,
        String memberKey,
        String name,
        String phone,
        String preferredLanguage,
        String careManager,
        String riskLevel,
        List<String> openGaps,
        int score,
        List<String> reasons,
        String status,
        String statusReason,
        Instant lastContactAt,
        String lastContactOutcome) {

    /** The same person with the score and reasons of another ranking. */
    public WorklistItem rescored(int newScore, List<String> newReasons) {
        return new WorklistItem(rank, memberKey, name, phone, preferredLanguage, careManager, riskLevel, openGaps,
                newScore, newReasons, status, statusReason, lastContactAt, lastContactOutcome);
    }

    public static WorklistItem of(long rank, WorklistEntry entry, GoldenMember member) {
        return new WorklistItem(rank, entry.getMemberKey(), member.getFirstName() + " " + member.getLastName(),
                entry.getStatus() == WorklistStatus.CALLABLE ? member.getPhone() : null,
                member.getPreferredLanguage(), entry.getCareManager(), member.getRiskLevel().label(),
                member.openMeasures().stream().map(CareMeasure::code).sorted().toList(), entry.getScore(),
                entry.getReasons(), entry.getStatus().code(), entry.getStatusReason(), entry.getLastContactAt(),
                entry.getLastContactOutcome() == null ? null : entry.getLastContactOutcome().code());
    }
}
