package com.memberrecord.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memberrecord.domain.AuditAction;
import com.memberrecord.domain.CareGap;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.GoldenMemberRecord;
import com.memberrecord.domain.MemberSnapshot;
import com.memberrecord.domain.SourceEvent;
import com.memberrecord.entity.AuditLog;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.MemberGap;
import com.memberrecord.entity.RawEvent;
import com.memberrecord.repository.AuditLogRepository;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.RawEventRepository;
import com.memberrecord.service.feed.FeedAdapter;
import com.memberrecord.service.feed.FeedParseResult;
import com.memberrecord.service.feed.FeedRecordContext;
import com.memberrecord.service.merge.GoldenRecordMerger;
import com.memberrecord.util.ContentHasher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Rebuilds golden records from every stored event of the given members, and saves the ones that changed. */
@Slf4j
@Service
public class GoldenRecordService {

    private final Map<String, FeedAdapter> adapters;
    private final RawEventRepository rawEvents;
    private final GoldenMemberRepository members;
    private final AuditLogRepository audit;
    private final WorklistService worklist;
    private final GoldenRecordMerger merger;
    private final ObjectMapper json;
    private final Clock clock;

    public GoldenRecordService(List<FeedAdapter> adapters, RawEventRepository rawEvents,
                               GoldenMemberRepository members, AuditLogRepository audit, WorklistService worklist,
                               GoldenRecordMerger merger, ObjectMapper json, Clock clock) {
        this.adapters = adapters.stream().collect(Collectors.toMap(a -> a.source() + "/" + a.feed(), a -> a));
        this.rawEvents = rawEvents;
        this.members = members;
        this.audit = audit;
        this.worklist = worklist;
        this.merger = merger;
        this.json = json;
        this.clock = clock;
    }

    /** Needs the caller's transaction, which must already hold the tenant lock. Returns how many changed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int rebuild(String tenantId, String source, Collection<String> memberKeys) {
        if (memberKeys.isEmpty()) {
            return 0;
        }
        List<GoldenMemberRecord> merged = merge(tenantId, source, memberKeys);
        Map<String, GoldenMember> current = members.findByTenantIdAndMemberKeyIn(tenantId, memberKeys).stream()
                .collect(Collectors.toMap(GoldenMember::getMemberKey, Function.identity()));

        Instant now = clock.instant();
        List<GoldenMember> changed = new ArrayList<>();
        List<AuditLog> history = new ArrayList<>();
        for (GoldenMemberRecord record : merged) {
            GoldenMember member = current.get(record.memberKey());
            String fingerprint = ContentHasher.sha256(record.toString());
            if (member != null && fingerprint.equals(member.getFingerprint())) {
                continue;
            }
            boolean created = member == null;
            if (created) {
                member = new GoldenMember();
                member.setTenantId(tenantId);
                member.setMemberKey(record.memberKey());
            }
            copy(record, member);
            member.setFingerprint(fingerprint);
            member.setUpdatedAt(now);
            changed.add(member);
            history.add(AuditLog.of(tenantId, record.memberKey(),
                    created ? AuditAction.MEMBER_CREATED : AuditAction.MEMBER_UPDATED,
                    "snapshot=" + record.snapshotDate() + " open_gaps=" + record.openGaps(), now));
        }
        List<GoldenMember> saved = members.saveAll(changed);
        members.flush();
        audit.saveAll(history);
        worklist.refresh(tenantId, saved);
        return saved.size();
    }

    private List<GoldenMemberRecord> merge(String tenantId, String source, Collection<String> memberKeys) {
        Map<String, List<MemberSnapshot>> snapshots = new HashMap<>();
        Map<String, List<ClaimEvent>> claims = new HashMap<>();
        int unreadable = 0;
        for (RawEvent stored : rawEvents.findByTenantIdAndSourceAndMemberKeyIn(tenantId, source, memberKeys)) {
            Optional<SourceEvent> event = parse(stored);
            if (event.isEmpty()) {
                unreadable++;
                continue;
            }
            switch (event.get()) {
                case MemberSnapshot s -> snapshots.computeIfAbsent(s.memberKey(), k -> new ArrayList<>()).add(s);
                case ClaimEvent c -> claims.computeIfAbsent(c.memberKey(), k -> new ArrayList<>()).add(c);
            }
        }
        if (unreadable > 0) {
            log.error("stored events no longer parse; check recent adapter changes count={}", unreadable);
        }
        return memberKeys.stream()
                .map(key -> merger.merge(snapshots.getOrDefault(key, List.of()), claims.getOrDefault(key, List.of())))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<SourceEvent> parse(RawEvent stored) {
        FeedAdapter adapter = adapters.get(stored.getSource() + "/" + stored.getFeed());
        FeedRecordContext context = new FeedRecordContext(stored.getEventDate(), stored.getContentHash());
        try {
            return adapter.parse(json.readTree(stored.getPayload()), context) instanceof FeedParseResult.Accepted ok
                    ? Optional.of(ok.event()) : Optional.empty();
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }

    private static void copy(GoldenMemberRecord from, GoldenMember to) {
        to.setFirstName(from.firstName());
        to.setLastName(from.lastName());
        to.setSex(from.sex());
        to.setBirthYear(from.birthYear());
        to.setPreferredLanguage(from.preferredLanguage());
        to.setPhone(from.phone());
        to.setPhoneChangedOn(from.phoneChangedOn());
        to.setCareManager(from.careManager());
        to.setRiskLevel(from.riskLevel());
        to.setLastContactAt(from.lastContactAt());
        to.setLastContactOutcome(from.lastContactOutcome());
        to.setPhoneAllowed(from.phoneAllowed());
        to.setSmsAllowed(from.smsAllowed());
        to.setDoNotContact(from.doNotContact());
        to.setDeceasedDate(from.deceasedDate());
        to.setNeedsReview(from.needsReview());
        to.setIssues(from.issues().stream().map(Enum::name).toList());
        to.setSnapshotDate(from.snapshotDate());
        to.getGaps().clear();
        from.gaps().forEach(gap -> to.getGaps().add(gap(gap)));
    }

    private static MemberGap gap(CareGap from) {
        MemberGap gap = new MemberGap();
        gap.setMeasure(from.measure());
        gap.setStatus(from.status());
        gap.setEvidence(from.evidence());
        gap.setEvidenceDate(from.evidenceDate());
        return gap;
    }
}
