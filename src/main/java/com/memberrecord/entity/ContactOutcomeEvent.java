package com.memberrecord.entity;

import com.memberrecord.domain.ContactOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** The result of one call, as an agent reported it. */
@Entity
@Table(name = "contact_outcomes")
@Getter
@Setter
@NoArgsConstructor
public class ContactOutcomeEvent {

    @Id
    @Column(name = "outcome_id")
    private UUID outcomeId;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "member_key")
    private String memberKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome")
    private ContactOutcome outcome;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "recorded_at")
    private Instant recordedAt;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Column(name = "request_hash")
    private String requestHash;
}
