package com.memberrecord.service;

import com.memberrecord.domain.AuditAction;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.dto.ContactOutcomeRequest;
import com.memberrecord.dto.ContactOutcomeResponse;
import com.memberrecord.entity.AuditLog;
import com.memberrecord.entity.ContactOutcomeEvent;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.exception.ApiException;
import com.memberrecord.repository.AuditLogRepository;
import com.memberrecord.repository.ContactOutcomeRepository;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.TenantRepository;
import com.memberrecord.util.ContentHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Saves call results as events and moves the member on the worklist in the same transaction. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContactOutcomeService {

    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9._:-]{8,128}");
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final ContactOutcomeRepository outcomes;
    private final GoldenMemberRepository members;
    private final TenantRepository tenants;
    private final AuditLogRepository audit;
    private final WorklistService worklist;
    private final Clock clock;

    @Transactional
    public ContactOutcomeResponse record(String tenantId, String idempotencyKey, ContactOutcomeRequest request) {
        if (idempotencyKey == null || !IDEMPOTENCY_KEY.matcher(idempotencyKey).matches()) {
            throw ApiException.badRequest("INVALID_IDEMPOTENCY_KEY",
                    "The Idempotency-Key header is required: 8 to 128 letters, digits or . _ : - characters.");
        }
        String memberKey = request.memberKey().strip();
        ContactOutcome outcome = ContactOutcome.fromCode(request.outcome())
                .orElseThrow(() -> ApiException.badRequest("INVALID_OUTCOME",
                        "outcome must be reached, voicemail, no_answer, wrong_number or opted_out."));
        Instant occurredAt = occurredAt(request.occurredAt());
        String requestHash = ContentHasher.sha256(memberKey + "|" + outcome.code() + "|" + occurredAt);

        // Taken before looking for an earlier copy, so two identical requests cannot both be new.
        tenants.lockForWrite(tenantId);
        Optional<ContactOutcomeEvent> earlier = outcomes.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        if (earlier.isPresent()) {
            if (!earlier.get().getRequestHash().equals(requestHash)) {
                throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED",
                        "This Idempotency-Key was already used for a different outcome.");
            }
            log.info("outcome replayed outcome_id={}", earlier.get().getOutcomeId());
            return ContactOutcomeResponse.of(earlier.get(), true);
        }

        GoldenMember member = members.findByTenantIdAndMemberKey(tenantId, memberKey)
                .orElseThrow(() -> ApiException.notFound("MEMBER_NOT_FOUND", "No such member."));
        ContactOutcomeEvent event = new ContactOutcomeEvent();
        event.setOutcomeId(UUID.randomUUID());
        event.setTenantId(tenantId);
        event.setMemberKey(memberKey);
        event.setOutcome(outcome);
        event.setOccurredAt(occurredAt);
        event.setRecordedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        event.setIdempotencyKey(idempotencyKey);
        event.setRequestHash(requestHash);
        outcomes.saveAndFlush(event);

        audit.save(AuditLog.of(tenantId, memberKey, AuditAction.OUTCOME_RECORDED, "outcome=" + outcome.code(),
                event.getRecordedAt()));
        worklist.refresh(tenantId, List.of(member));
        log.info("outcome saved outcome_id={}", event.getOutcomeId());
        return ContactOutcomeResponse.of(event, false);
    }

    private Instant occurredAt(String text) {
        Instant value;
        try {
            value = OffsetDateTime.parse(text).toInstant().truncatedTo(ChronoUnit.MICROS);
        } catch (DateTimeException e) {
            throw ApiException.badRequest("INVALID_OCCURRED_AT",
                    "occurred_at must include an offset, for example 2026-12-15T14:30:00Z.");
        }
        if (value.isAfter(clock.instant().plus(CLOCK_SKEW))) {
            throw ApiException.badRequest("INVALID_OCCURRED_AT", "occurred_at is in the future.");
        }
        return value;
    }
}
