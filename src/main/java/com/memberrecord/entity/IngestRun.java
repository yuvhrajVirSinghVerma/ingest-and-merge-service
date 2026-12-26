package com.memberrecord.entity;

import com.memberrecord.domain.FeedType;
import com.memberrecord.domain.RunStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One attempt to load one file, with its counts. */
@Entity
@Table(name = "ingest_runs")
@Getter
@Setter
@NoArgsConstructor
public class IngestRun {

    @Id
    @Column(name = "run_id")
    private UUID runId;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "source")
    private String source;

    @Enumerated(EnumType.STRING)
    @Column(name = "feed")
    private FeedType feed;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private RunStatus status;

    @Column(name = "received")
    private int received;

    @Column(name = "new_events")
    private int newEvents;

    @Column(name = "duplicates")
    private int duplicates;

    @Column(name = "rejected")
    private int rejected;

    @Column(name = "members_changed")
    private int membersChanged;

    @Convert(converter = StringListConverter.class)
    @Column(name = "unknown_fields")
    private List<String> unknownFields = List.of();

    @Column(name = "error_code")
    private String errorCode;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;
}
