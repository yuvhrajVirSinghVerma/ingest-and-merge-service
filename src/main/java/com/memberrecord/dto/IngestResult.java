package com.memberrecord.dto;

import com.memberrecord.domain.RunStatus;

import java.util.List;
import java.util.UUID;

/** What happened to a file. Rejections are listed by position, never by member. */
public record IngestResult(
        UUID runId,
        String feed,
        RunStatus status,
        int received,
        int newEvents,
        int duplicates,
        int rejected,
        int membersChanged,
        List<String> unknownFields,
        List<Rejection> rejections) {

    public record Rejection(int index, String reason, String field) {
    }
}
