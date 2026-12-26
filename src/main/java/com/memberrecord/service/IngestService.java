package com.memberrecord.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memberrecord.config.GoldenRecordProperties;
import com.memberrecord.domain.FeedType;
import com.memberrecord.domain.RunStatus;
import com.memberrecord.dto.IngestResult;
import com.memberrecord.entity.DeadLetter;
import com.memberrecord.entity.IngestRun;
import com.memberrecord.exception.ApiException;
import com.memberrecord.logging.SafeErrorDescriber;
import com.memberrecord.repository.DeadLetterRepository;
import com.memberrecord.repository.IngestRunRepository;
import com.memberrecord.service.feed.FeedAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Loads one file. The run is recorded in its own transactions, so a failed load still shows on
 * the status page, while {@link IngestTransactionService} stores the data in a single one.
 */
@Slf4j
@Service
public class IngestService {

    private final Map<FeedType, FeedAdapter> adapters = new EnumMap<>(FeedType.class);
    private final IngestTransactionService transactions;
    private final IngestRunRepository runs;
    private final DeadLetterRepository deadLetters;
    private final ObjectMapper json;
    private final Clock clock;
    private final int maxRecords;

    public IngestService(List<FeedAdapter> adapters, IngestTransactionService transactions, IngestRunRepository runs,
                         DeadLetterRepository deadLetters, ObjectMapper json, Clock clock,
                         GoldenRecordProperties properties) {
        adapters.forEach(adapter -> this.adapters.put(adapter.feed(), adapter));
        this.transactions = transactions;
        this.runs = runs;
        this.deadLetters = deadLetters;
        this.json = json;
        this.clock = clock;
        this.maxRecords = properties.ingest().maxRecords();
    }

    public IngestResult ingest(String tenantId, FeedType feed, JsonNode body) {
        FeedAdapter adapter = adapters.get(feed);
        JsonNode data = body.get("data");
        if (data == null || !data.isArray()) {
            throw ApiException.badRequest("INVALID_ENVELOPE", "The body needs a 'data' array.");
        }
        if (data.size() > maxRecords) {
            throw new ApiException(413, "TOO_MANY_RECORDS", "Send at most " + maxRecords + " records at a time.");
        }
        List<JsonNode> records = new ArrayList<>(data.size());
        data.forEach(records::add);
        return load(tenantId, adapter, adapter.needsSnapshotDate() ? snapshotDate(body) : null, records);
    }

    /** Tries dead letters again, after an adapter has been fixed or extended. */
    public List<IngestResult> replayDeadLetters(String tenantId) {
        Map<String, List<DeadLetter>> files = new LinkedHashMap<>();
        for (DeadLetter letter
                : deadLetters.findTop5000ByTenantIdAndResolvedAtIsNullOrderByDeadLetterIdAsc(tenantId)) {
            files.computeIfAbsent(letter.getFeed() + "|" + letter.getContextDate(), k -> new ArrayList<>()).add(letter);
        }
        List<IngestResult> results = new ArrayList<>();
        for (List<DeadLetter> file : files.values()) {
            DeadLetter first = file.get(0);
            LocalDate date = first.getContextDate().isEmpty() ? null : LocalDate.parse(first.getContextDate());
            List<JsonNode> records = file.stream().map(letter -> read(letter.getPayload())).toList();
            results.add(load(tenantId, adapters.get(first.getFeed()), date, records));
        }
        return results;
    }

    private IngestResult load(String tenantId, FeedAdapter adapter, LocalDate snapshotDate, List<JsonNode> records) {
        IngestRun run = startRun(tenantId, adapter, records.size());
        try {
            IngestResult result = transactions.store(run, adapter, snapshotDate, records);
            log(result);
            return result;
        } catch (RuntimeException e) {
            log.error("ingest failed run_id={} feed={} type={}", run.getRunId(), adapter.feed().code(),
                    SafeErrorDescriber.type(e));
            markFailed(run, e);
            throw e;
        }
    }

    private IngestRun startRun(String tenantId, FeedAdapter adapter, int received) {
        IngestRun run = new IngestRun();
        run.setRunId(UUID.randomUUID());
        run.setTenantId(tenantId);
        run.setSource(adapter.source());
        run.setFeed(adapter.feed());
        run.setStatus(RunStatus.RUNNING);
        run.setReceived(received);
        run.setStartedAt(clock.instant());
        return runs.save(run);
    }

    private void markFailed(IngestRun run, RuntimeException cause) {
        try {
            run.setStatus(RunStatus.FAILED);
            run.setErrorCode(SafeErrorDescriber.type(cause));
            run.setFinishedAt(clock.instant());
            runs.save(run);
        } catch (RuntimeException e) {
            // The database may be the thing that failed. Keep the original error.
            log.error("could not mark run as failed run_id={} type={}", run.getRunId(), SafeErrorDescriber.type(e));
        }
    }

    private static LocalDate snapshotDate(JsonNode body) {
        JsonNode value = body.get("snapshot_date");
        try {
            if (value != null && value.isTextual()) {
                return LocalDate.parse(value.textValue());
            }
        } catch (DateTimeException e) {
            // Falls through to the same error as a missing date.
        }
        throw ApiException.badRequest("INVALID_ENVELOPE", "'snapshot_date' is required, as YYYY-MM-DD.");
    }

    private JsonNode read(String payload) {
        try {
            return json.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored payload is not valid JSON");
        }
    }

    /** Field names come from the caller, so only their count is logged. */
    private static void log(IngestResult r) {
        String line = "ingest finished run_id={} feed={} status={} received={} new={} duplicates={} rejected={} "
                + "members_changed={} unknown_fields={}";
        Object[] values = {r.runId(), r.feed(), r.status(), r.received(), r.newEvents(), r.duplicates(),
                r.rejected(), r.membersChanged(), r.unknownFields().size()};
        if (r.status() == RunStatus.COMPLETED) {
            log.info(line, values);
        } else {
            log.warn(line, values);
        }
    }
}
