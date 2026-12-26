package com.memberrecord.entity;

import com.memberrecord.domain.FeedType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A record we could not read, kept with the reason so it can be replayed. Written by SQL. */
@Entity
@Table(name = "dead_letters")
@Getter
@NoArgsConstructor
public class DeadLetter {

    @Id
    @Column(name = "dead_letter_id")
    private Long deadLetterId;

    @Column(name = "tenant_id")
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "feed")
    private FeedType feed;

    /** The file's snapshot date, or blank for feeds that have none. */
    @Column(name = "context_date")
    private String contextDate;

    @Column(name = "payload", insertable = false, updatable = false)
    private String payload;

    @Column(name = "resolved_at")
    private Instant resolvedAt;
}
