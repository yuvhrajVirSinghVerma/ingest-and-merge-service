package com.memberrecord.domain;

/** Problems in a record we still accept. They are shown on the status page, never hidden. */
public enum DataIssue {
    MISSING_PHONE,
    INVALID_PHONE,
    CONTRADICTORY_CONTACT_PREFS,
    CONTACT_AFTER_SNAPSHOT,
    GAP_CONFLICT,
    IDENTITY_CONFLICT
}
