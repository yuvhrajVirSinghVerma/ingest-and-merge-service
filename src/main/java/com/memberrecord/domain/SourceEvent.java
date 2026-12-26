package com.memberrecord.domain;

import java.time.LocalDate;

/** A validated record in our own vocabulary, whatever the source called its fields. */
public sealed interface SourceEvent permits MemberSnapshot, ClaimEvent {

    String memberKey();

    /** When this became true at the source. Merging uses this, never our arrival time. */
    LocalDate eventDate();

    String contentHash();
}
