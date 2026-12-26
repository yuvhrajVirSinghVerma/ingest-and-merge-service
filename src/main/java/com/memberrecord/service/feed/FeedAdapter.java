package com.memberrecord.service.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.memberrecord.domain.FeedType;

import java.util.Set;

/**
 * Translates one source's records into our own events. To support a new feed, or a source with
 * other field names, add an implementation; the ingest service does not change.
 */
public interface FeedAdapter {

    String source();

    FeedType feed();

    /** Whether files of this feed carry one {@code snapshot_date} for all of their records. */
    boolean needsSnapshotDate();

    /** Paths this adapter understands, such as {@code contact_prefs.phone}. */
    Set<String> knownFields();

    FeedParseResult parse(JsonNode record, FeedRecordContext context);
}
