package com.memberrecord.dto;

import com.memberrecord.entity.IngestRun;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Totals only. Nothing here identifies a member. */
public record IngestStatusResponse(
        String tenant,
        LocalDate worklistDate,
        Map<String, Long> totals,
        Map<String, Long> worklist,
        Map<String, Long> openGaps,
        Map<String, Long> dataIssues,
        Map<String, Long> openDeadLetters,
        Run lastRun,
        List<Run> recentRuns) {

    public record Run(UUID runId, String feed, String status, int received, int newEvents, int duplicates,
                      int rejected, int membersChanged, List<String> unknownFields, String errorCode,
                      Instant startedAt, Instant finishedAt) {

        public static Run of(IngestRun run) {
            return new Run(run.getRunId(), run.getFeed().code(), run.getStatus().name(), run.getReceived(),
                    run.getNewEvents(), run.getDuplicates(), run.getRejected(), run.getMembersChanged(),
                    run.getUnknownFields(), run.getErrorCode(), run.getStartedAt(), run.getFinishedAt());
        }
    }
}
