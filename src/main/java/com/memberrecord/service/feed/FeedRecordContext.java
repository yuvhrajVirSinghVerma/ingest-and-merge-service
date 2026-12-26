package com.memberrecord.service.feed;

import java.time.LocalDate;

/** Facts about a record that live outside it. {@code snapshotDate} is null for claims. */
public record FeedRecordContext(LocalDate snapshotDate, String contentHash) {
}
