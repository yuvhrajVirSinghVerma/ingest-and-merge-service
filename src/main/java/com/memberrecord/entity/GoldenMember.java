package com.memberrecord.entity;

import com.memberrecord.domain.CareGap;
import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.RiskLevel;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The one trusted record for a member of one tenant. */
@Entity
@Table(name = "golden_members")
@IdClass(TenantMemberId.class)
@Getter
@Setter
@NoArgsConstructor
public class GoldenMember {

    @Id
    @Column(name = "tenant_id")
    private String tenantId;

    @Id
    @Column(name = "member_key")
    private String memberKey;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    @Column(name = "sex")
    private String sex;

    @Column(name = "birth_year")
    private Integer birthYear;

    @Column(name = "preferred_language")
    private String preferredLanguage;

    @Column(name = "phone")
    private String phone;

    @Column(name = "phone_changed_on")
    private LocalDate phoneChangedOn;

    @Column(name = "care_manager")
    private String careManager;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level")
    private RiskLevel riskLevel;

    @Column(name = "last_contact_at")
    private Instant lastContactAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_contact_outcome")
    private ContactOutcome lastContactOutcome;

    @Column(name = "phone_allowed")
    private boolean phoneAllowed;

    @Column(name = "sms_allowed")
    private boolean smsAllowed;

    @Column(name = "do_not_contact")
    private boolean doNotContact;

    @Column(name = "deceased_date")
    private LocalDate deceasedDate;

    @Column(name = "needs_review")
    private boolean needsReview;

    @Convert(converter = StringListConverter.class)
    @Column(name = "issues")
    private List<String> issues = List.of();

    @Column(name = "snapshot_date")
    private LocalDate snapshotDate;

    /** Hash of the merged content, used to skip writes that would change nothing. */
    @Column(name = "fingerprint")
    private String fingerprint;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "member_gaps", joinColumns = {
            @JoinColumn(name = "tenant_id", referencedColumnName = "tenant_id"),
            @JoinColumn(name = "member_key", referencedColumnName = "member_key")})
    private List<MemberGap> gaps = new ArrayList<>();

    /** Null until first saved, which is how Spring Data knows to insert rather than update. */
    @Version
    @Column(name = "version")
    private Integer version;

    public List<CareMeasure> openMeasures() {
        return gaps.stream().filter(gap -> gap.getStatus() == CareGap.Status.OPEN)
                .map(MemberGap::getMeasure).sorted().toList();
    }
}
