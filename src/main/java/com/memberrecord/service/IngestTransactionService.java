package com.memberrecord.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.memberrecord.domain.RunStatus;
import com.memberrecord.domain.SourceEvent;
import com.memberrecord.dto.IngestResult;
import com.memberrecord.entity.IngestRun;
import com.memberrecord.repository.DeadLetterRepository;
import com.memberrecord.repository.IngestRunRepository;
import com.memberrecord.repository.RawEventRepository;
import com.memberrecord.repository.TenantRepository;
import com.memberrecord.service.feed.FeedAdapter;
import com.memberrecord.service.feed.FeedParseResult;
import com.memberrecord.service.feed.FeedRecordContext;
import com.memberrecord.util.ContentHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The all-or-nothing part of a load: store new events, set bad records aside and rebuild the
 * members affected. A failure leaves the previous golden records in place.
 */
@Service
@RequiredArgsConstructor
public class IngestTransactionService {

    private static final int MAX_LISTED = 50;

    private final TenantRepository tenants;
    private final RawEventRepository rawEvents;
    private final DeadLetterRepository deadLetters;
    private final IngestRunRepository runs;
    private final GoldenRecordService goldenRecords;
    private final ObjectMapper json;
    private final Clock clock;

    private record Accepted(SourceEvent event, JsonNode payload) {
    }

    private record Rejected(int index, String reason, String field, String hash, JsonNode payload) {
    }

    @Transactional
    public IngestResult store(IngestRun run, FeedAdapter adapter, LocalDate snapshotDate, List<JsonNode> records) {
        List<Accepted> accepted = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        Set<String> unknownFields = new TreeSet<>();
        for (int i = 0; i < records.size(); i++) {
            JsonNode record = records.get(i);
            String hash = ContentHasher.ofJson(record);
            collectUnknown(record, "", adapter.knownFields(), unknownFields);
            switch (adapter.parse(record, new FeedRecordContext(snapshotDate, hash))) {
                case FeedParseResult.Accepted ok -> accepted.add(new Accepted(ok.event(), record));
                case FeedParseResult.Rejected bad ->
                        rejected.add(new Rejected(i, bad.reason(), bad.field(), hash, record));
            }
        }

        // Taken before the insert, so two loads can never both miss each other's events.
        tenants.lockForWrite(run.getTenantId());
        updateDeadLetters(run, snapshotDate == null ? "" : snapshotDate.toString(), accepted, rejected);
        List<String> newKeys = accepted.isEmpty() ? List.of() : rawEvents.insertNew(run.getTenantId(),
                run.getSource(), run.getFeed().name(), run.getRunId(), eventRows(accepted));
        int changed = goldenRecords.rebuild(run.getTenantId(), run.getSource(), new TreeSet<>(newKeys));

        IngestResult result = new IngestResult(run.getRunId(), run.getFeed().code(),
                status(records.size(), rejected.size(), unknownFields), records.size(), newKeys.size(),
                accepted.size() - newKeys.size(), rejected.size(), changed, List.copyOf(unknownFields),
                rejected.stream().limit(MAX_LISTED)
                        .map(r -> new IngestResult.Rejection(r.index(), r.reason(), r.field())).toList());
        finish(run, result);
        return result;
    }

    private void updateDeadLetters(IngestRun run, String contextDate, List<Accepted> accepted,
                                   List<Rejected> rejected) {
        if (!rejected.isEmpty()) {
            deadLetters.upsertAll(run.getTenantId(), run.getSource(), run.getFeed().name(), contextDate,
                    run.getRunId(), rejectedRows(rejected));
        }
        if (!accepted.isEmpty()) {
            deadLetters.resolve(run.getTenantId(), run.getSource(), run.getFeed().name(), contextDate,
                    accepted.stream().map(a -> a.event().contentHash()).distinct().toList());
        }
    }

    private String eventRows(List<Accepted> accepted) {
        ArrayNode rows = json.createArrayNode();
        accepted.forEach(a -> rows.addObject()
                .put("member_key", a.event().memberKey())
                .put("event_date", a.event().eventDate().toString())
                .put("content_hash", a.event().contentHash())
                .set("payload", a.payload()));
        return rows.toString();
    }

    private String rejectedRows(List<Rejected> rejected) {
        ArrayNode rows = json.createArrayNode();
        rejected.forEach(r -> rows.addObject()
                .put("payload_hash", r.hash())
                .put("reason", r.reason())
                .put("field", r.field())
                .set("payload", r.payload()));
        return rows.toString();
    }

    private void finish(IngestRun run, IngestResult result) {
        IngestRun saved = runs.findById(run.getRunId()).orElseThrow();
        saved.setStatus(result.status());
        saved.setNewEvents(result.newEvents());
        saved.setDuplicates(result.duplicates());
        saved.setRejected(result.rejected());
        saved.setMembersChanged(result.membersChanged());
        saved.setUnknownFields(result.unknownFields());
        saved.setFinishedAt(clock.instant());
        runs.save(saved);
    }

    private static RunStatus status(int received, int rejected, Set<String> unknownFields) {
        if (received > 0 && rejected == received) {
            return RunStatus.REJECTED;
        }
        return rejected > 0 || !unknownFields.isEmpty() ? RunStatus.COMPLETED_WITH_WARNINGS : RunStatus.COMPLETED;
    }

    /** New fields stay in the stored payload and are reported, so drift is never silent. */
    private static void collectUnknown(JsonNode node, String prefix, Set<String> known, Set<String> unknown) {
        for (Iterator<String> names = node.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            String path = prefix + name;
            if (!known.contains(path)) {
                if (unknown.size() < MAX_LISTED) {
                    unknown.add((path.length() > 64 ? path.substring(0, 64) : path).replace('|', '_'));
                }
            } else if (node.get(name).isObject()) {
                collectUnknown(node.get(name), path + ".", known, unknown);
            }
        }
    }
}
