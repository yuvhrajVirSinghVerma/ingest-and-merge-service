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

import java.time.LocalDate;

/** A stored source record. It has no setters: rows are added by SQL and never changed. */
@Entity
@Table(name = "raw_events")
@Getter
@NoArgsConstructor
public class RawEvent {

    @Id
    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "source")
    private String source;

    @Enumerated(EnumType.STRING)
    @Column(name = "feed")
    private FeedType feed;

    @Column(name = "member_key")
    private String memberKey;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "content_hash")
    private String contentHash;

    @Column(name = "payload", insertable = false, updatable = false)
    private String payload;
}
