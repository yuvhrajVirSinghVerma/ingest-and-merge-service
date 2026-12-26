package com.memberrecord.service;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.WorklistStatus;
import com.memberrecord.dto.WorklistItem;
import com.memberrecord.dto.WorklistResponse;
import com.memberrecord.entity.ContactOutcomeEvent;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.WorklistEntry;
import com.memberrecord.repository.ContactOutcomeRepository;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.TenantRepository;
import com.memberrecord.repository.WorklistEntryRepository;
import com.memberrecord.service.worklist.ContactEligibilityRules;
import com.memberrecord.service.worklist.WorklistCandidate;
import com.memberrecord.service.worklist.WorklistDateProvider;
import com.memberrecord.service.worklist.WorklistPriorityPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Keeps each member's worklist entry in step with their golden record and call outcomes. */
@Service
@RequiredArgsConstructor
public class WorklistService {

    private final WorklistEntryRepository entries;
    private final GoldenMemberRepository members;
    private final ContactOutcomeRepository outcomes;
    private final TenantRepository tenants;
    private final ContactEligibilityRules eligibility;
    private final WorklistPriorityPolicy policy;
    private final WorklistDateProvider date;

    /** Needs the caller's transaction, which must already hold the tenant lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refresh(String tenantId, Collection<GoldenMember> changed) {
        if (changed.isEmpty()) {
            return;
        }
        List<String> keys = changed.stream().map(GoldenMember::getMemberKey).toList();
        Map<String, ContactOutcomeEvent> latest = outcomes.findLatest(tenantId, keys).stream()
                .collect(Collectors.toMap(ContactOutcomeEvent::getMemberKey, Function.identity()));
        Set<String> optedOut = new HashSet<>(
                outcomes.findMemberKeysWithOutcome(tenantId, ContactOutcome.OPTED_OUT, keys));
        Map<String, WorklistEntry> current = entries.findByTenantIdAndMemberKeyIn(tenantId, keys).stream()
                .collect(Collectors.toMap(WorklistEntry::getMemberKey, Function.identity()));

        LocalDate asOf = date.current();
        List<WorklistEntry> updated = new ArrayList<>();
        for (GoldenMember member : changed) {
            String key = member.getMemberKey();
            WorklistCandidate candidate = candidate(member, latest.get(key), optedOut.contains(key));
            WorklistEntry entry = current.getOrDefault(key, new WorklistEntry());
            entry.setTenantId(tenantId);
            entry.setMemberKey(key);
            score(entry, candidate, asOf);
            updated.add(entry);
        }
        entries.saveAll(updated);
    }

    /** Rescores up to {@code size} entries from another day or another policy. Returns how many. */
    @Transactional
    public int refreshStale(String tenantId, int size) {
        tenants.lockForWrite(tenantId);
        List<String> keys = entries.findStaleMemberKeys(tenantId, date.current(), policy.version(), size);
        if (!keys.isEmpty()) {
            refresh(tenantId, members.findByTenantIdAndMemberKeyIn(tenantId, keys));
        }
        return keys.size();
    }

    @Transactional(readOnly = true)
    public WorklistResponse find(String tenantId, WorklistStatus status, String careManager, CareMeasure measure,
                                 int page, int size) {
        String manager = careManager == null ? "" : careManager.strip();
        String gap = measure == null ? "" : measure.name();
        long offset = (long) page * size;

        List<WorklistEntry> ranked = entries.findRanked(tenantId, status.name(), manager, gap, size, offset);
        Map<String, GoldenMember> byKey = ranked.isEmpty() ? Map.of()
                : members.findByTenantIdAndMemberKeyIn(tenantId,
                        ranked.stream().map(WorklistEntry::getMemberKey).toList()).stream()
                .collect(Collectors.toMap(GoldenMember::getMemberKey, Function.identity()));

        List<WorklistItem> items = new ArrayList<>(ranked.size());
        for (WorklistEntry entry : ranked) {
            items.add(WorklistItem.of(offset + items.size() + 1, entry, byKey.get(entry.getMemberKey())));
        }
        return new WorklistResponse(date.current(), policy.version(),
                entries.countRanked(tenantId, status.name(), manager, gap), page, size, items);
    }

    private void score(WorklistEntry entry, WorklistCandidate candidate, LocalDate asOf) {
        ContactEligibilityRules.Eligibility result = eligibility.check(candidate);
        WorklistPriorityPolicy.Score score = policy.score(candidate, asOf);
        entry.setStatus(result.status());
        entry.setStatusReason(result.reason());
        entry.setScore(score.points());
        entry.setReasons(score.reasons());
        entry.setCareManager(candidate.careManager());
        entry.setLastContactAt(candidate.lastContactAt());
        entry.setLastContactOutcome(candidate.lastContactOutcome());
        entry.setAsOf(asOf);
        entry.setPolicyVersion(policy.version());
    }

    /** Uses whichever contact happened last: the one in the export or the one an agent reported. */
    private static WorklistCandidate candidate(GoldenMember m, ContactOutcomeEvent agent, boolean optedOut) {
        Instant contactAt = m.getLastContactAt();
        ContactOutcome outcome = m.getLastContactOutcome();
        if (agent != null && (contactAt == null || !agent.getOccurredAt().isBefore(contactAt))) {
            contactAt = agent.getOccurredAt();
            outcome = agent.getOutcome();
        }
        return new WorklistCandidate(m.getMemberKey(), m.getRiskLevel(), m.openMeasures(), m.getCareManager(),
                m.getPhone() != null, m.getPhoneChangedOn(), m.isPhoneAllowed(), m.isDoNotContact(), optedOut,
                m.getDeceasedDate() != null, m.isNeedsReview(), contactAt, outcome);
    }
}
