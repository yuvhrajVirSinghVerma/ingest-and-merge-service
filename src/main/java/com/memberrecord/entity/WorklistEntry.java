package com.memberrecord.entity;

import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.WorklistStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A member's current place in the worklist, stored so that reading the list is fast. */
@Entity
@Table(name = "worklist_entries")
@IdClass(TenantMemberId.class)
@Getter
@Setter
@NoArgsConstructor
public class WorklistEntry {

    @Id
    @Column(name = "tenant_id")
    private String tenantId;

    @Id
    @Column(name = "member_key")
    private String memberKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private WorklistStatus status;

    @Column(name = "status_reason")
    private String statusReason;

    @Column(name = "score")
    private int score;

    @Convert(converter = StringListConverter.class)
    @Column(name = "reasons")
    private List<String> reasons = List.of();

    @Column(name = "care_manager")
    private String careManager;

    @Column(name = "last_contact_at")
    private Instant lastContactAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_contact_outcome")
    private ContactOutcome lastContactOutcome;

    @Column(name = "as_of")
    private LocalDate asOf;

    @Column(name = "policy_version")
    private String policyVersion;

    @Version
    @Column(name = "version")
    private Integer version;
}
