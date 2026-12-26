package com.memberrecord.entity;

import com.memberrecord.domain.AuditAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "audit_logs_seq")
    @SequenceGenerator(name = "audit_logs_seq", sequenceName = "audit_logs_seq", allocationSize = 50)
    @Column(name = "audit_id")
    private Long auditId;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "member_key")
    private String memberKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "action")
    private AuditAction action;

    @Column(name = "detail")
    private String detail;

    @Column(name = "created_at")
    private Instant createdAt;

    public static AuditLog of(String tenantId, String memberKey, AuditAction action, String detail, Instant at) {
        AuditLog log = new AuditLog();
        log.tenantId = tenantId;
        log.memberKey = memberKey;
        log.action = action;
        log.detail = detail;
        log.createdAt = at;
        return log;
    }
}
