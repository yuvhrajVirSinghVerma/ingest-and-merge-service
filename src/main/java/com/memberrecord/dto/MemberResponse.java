package com.memberrecord.dto;

import com.memberrecord.domain.WorklistStatus;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.MemberGap;
import com.memberrecord.entity.WorklistEntry;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A golden record as the API returns it. The phone is only present when a call is allowed. */
public record MemberResponse(
        String memberKey,
        String firstName,
        String lastName,
        String sex,
        Integer birthYear,
        String preferredLanguage,
        String phone,
        String careManager,
        String riskLevel,
        Contact contact,
        List<Gap> gaps,
        List<String> dataIssues,
        LocalDate snapshotDate,
        Instant updatedAt) {

    public record Contact(String status, String statusReason, Instant lastContactAt, String lastContactOutcome) {
    }

    public record Gap(String measure, String status, String evidence, LocalDate evidenceDate) {
    }

    public static MemberResponse of(GoldenMember m, WorklistEntry entry) {
        return new MemberResponse(m.getMemberKey(), m.getFirstName(), m.getLastName(), m.getSex(), m.getBirthYear(),
                m.getPreferredLanguage(), entry.getStatus() == WorklistStatus.CALLABLE ? m.getPhone() : null,
                m.getCareManager(), m.getRiskLevel().label(),
                new Contact(entry.getStatus().code(), entry.getStatusReason(), entry.getLastContactAt(),
                        entry.getLastContactOutcome() == null ? null : entry.getLastContactOutcome().code()),
                m.getGaps().stream().map(MemberResponse::gap).sorted(Comparator.comparing(Gap::measure)).toList(),
                m.getIssues(), m.getSnapshotDate(), m.getUpdatedAt());
    }

    private static Gap gap(MemberGap gap) {
        return new Gap(gap.getMeasure().code(), gap.getStatus().name().toLowerCase(Locale.ROOT),
                gap.getEvidence().name().toLowerCase(Locale.ROOT), gap.getEvidenceDate());
    }
}
