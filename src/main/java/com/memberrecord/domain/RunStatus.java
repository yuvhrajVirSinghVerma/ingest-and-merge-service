package com.memberrecord.domain;

public enum RunStatus {
    RUNNING,
    COMPLETED,
    /** Loaded, but some records were rejected or the file had fields we do not know. */
    COMPLETED_WITH_WARNINGS,
    /** Not one record could be read, which usually means the format changed. */
    REJECTED,
    FAILED
}
