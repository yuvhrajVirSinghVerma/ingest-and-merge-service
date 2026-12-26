package com.memberrecord.service;

import com.memberrecord.domain.CareGap;
import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.FeedType;
import com.memberrecord.domain.WorklistStatus;
import com.memberrecord.dto.IngestStatusResponse;
import com.memberrecord.repository.ContactOutcomeRepository;
import com.memberrecord.repository.DeadLetterRepository;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.IngestRunRepository;
import com.memberrecord.repository.RawEventRepository;
import com.memberrecord.repository.WorklistEntryRepository;
import com.memberrecord.service.worklist.WorklistDateProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Totals for the status page. */
@Service
@RequiredArgsConstructor
public class IngestStatusService {

    private final GoldenMemberRepository members;
    private final RawEventRepository rawEvents;
    private final ContactOutcomeRepository outcomes;
    private final WorklistEntryRepository entries;
    private final DeadLetterRepository deadLetters;
    private final IngestRunRepository runs;
    private final WorklistDateProvider date;

    @Transactional(readOnly = true)
    public IngestStatusResponse status(String tenantId) {
        Map<String, Long> totals = new LinkedHashMap<>();
        totals.put("golden_members", members.countByTenantId(tenantId));
        totals.put("member_events", rawEvents.countByTenantIdAndFeed(tenantId, FeedType.MEMBERS));
        totals.put("claim_events", rawEvents.countByTenantIdAndFeed(tenantId, FeedType.CLAIMS));
        totals.put("contact_outcomes", outcomes.countByTenantId(tenantId));

        List<IngestStatusResponse.Run> recent = runs.findTop20ByTenantIdOrderByStartedAtDesc(tenantId).stream()
                .map(IngestStatusResponse.Run::of).toList();
        return new IngestStatusResponse(tenantId, date.current(), totals,
                counts(entries.countByStatus(tenantId)),
                counts(members.countGapsByMeasure(tenantId, CareGap.Status.OPEN)),
                counts(members.countByIssue(tenantId)),
                counts(deadLetters.countOpenByReason(tenantId)),
                recent.isEmpty() ? null : recent.get(0), recent);
    }

    private static Map<String, Long> counts(List<Object[]> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        rows.forEach(row -> counts.put(label(row[0]), ((Number) row[1]).longValue()));
        return counts;
    }

    private static String label(Object value) {
        return switch (value) {
            case WorklistStatus status -> status.code();
            case CareMeasure measure -> measure.code();
            default -> value.toString();
        };
    }
}
