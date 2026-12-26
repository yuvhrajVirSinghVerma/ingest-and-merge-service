package com.memberrecord.service.feed;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Strict access to a record's fields. A renamed or mistyped field fails with its name. */
final class JsonFieldReader {

    static final class FieldProblem extends RuntimeException {
        private final String reason;
        private final String field;

        FieldProblem(String reason, String field) {
            super(reason, null, false, false);
            this.reason = reason;
            this.field = field;
        }

        FeedParseResult.Rejected toRejection() {
            return new FeedParseResult.Rejected(reason, field);
        }
    }

    private final JsonNode record;
    private final String prefix;

    JsonFieldReader(JsonNode record) {
        this(record, "");
    }

    private JsonFieldReader(JsonNode record, String prefix) {
        this.record = record;
        this.prefix = prefix;
    }

    /** The field must be present, even if its value is null. This is what catches renames. */
    private JsonNode present(String name) {
        JsonNode value = record.get(name);
        if (value == null) {
            throw new FieldProblem("MISSING_FIELD", prefix + name);
        }
        return value;
    }

    String text(String name) {
        String value = optionalText(name);
        if (value == null) {
            throw new FieldProblem("EMPTY_FIELD", prefix + name);
        }
        return value;
    }

    /** Null when the value is null or blank. */
    String optionalText(String name) {
        JsonNode value = present(name);
        if (value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw invalid(name);
        }
        return value.textValue().isBlank() ? null : value.textValue().strip();
    }

    Integer optionalInt(String name) {
        JsonNode value = present(name);
        if (value.isNull()) {
            return null;
        }
        if (!value.isInt()) {
            throw invalid(name);
        }
        return value.intValue();
    }

    boolean bool(String name) {
        JsonNode value = present(name);
        if (!value.isBoolean()) {
            throw invalid(name);
        }
        return value.booleanValue();
    }

    LocalDate date(String name) {
        LocalDate value = optionalDate(name);
        if (value == null) {
            throw new FieldProblem("EMPTY_FIELD", prefix + name);
        }
        return value;
    }

    LocalDate optionalDate(String name) {
        String value = optionalText(name);
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeException e) {
            throw invalid(name);
        }
    }

    /** Needs an offset or Z, because a time without one could be hours wrong. */
    Instant optionalInstant(String name) {
        String value = optionalText(name);
        try {
            return value == null ? null : OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeException e) {
            throw invalid(name);
        }
    }

    JsonNode array(String name) {
        JsonNode value = present(name);
        if (!value.isArray()) {
            throw invalid(name);
        }
        return value;
    }

    JsonFieldReader object(String name) {
        JsonNode value = present(name);
        if (!value.isObject()) {
            throw invalid(name);
        }
        return new JsonFieldReader(value, prefix + name + ".");
    }

    FieldProblem invalid(String name) {
        return new FieldProblem("INVALID_VALUE", prefix + name);
    }
}
