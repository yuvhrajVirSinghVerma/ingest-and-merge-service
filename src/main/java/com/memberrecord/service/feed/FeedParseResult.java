package com.memberrecord.service.feed;

import com.memberrecord.domain.SourceEvent;

public sealed interface FeedParseResult {

    record Accepted(SourceEvent event) implements FeedParseResult {
    }

    /** {@code field} is the field's name. It never holds the value. */
    record Rejected(String reason, String field) implements FeedParseResult {
    }
}
