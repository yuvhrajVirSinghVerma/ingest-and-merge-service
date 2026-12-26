package com.memberrecord.service.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ClaimEvent;
import com.memberrecord.domain.FeedType;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

/** Reads claims from Veridian's {@code GET /v1/claims/recent} feed. */
@Component
public class VeridianClaimFeedAdapter implements FeedAdapter {

    private static final String CLOSES_GAP = "closes_gap";
    private static final String INFORMATIONAL = "informational";

    @Override
    public String source() {
        return VeridianMemberFeedAdapter.SOURCE;
    }

    @Override
    public FeedType feed() {
        return FeedType.CLAIMS;
    }

    @Override
    public boolean needsSnapshotDate() {
        return false;
    }

    @Override
    public Set<String> knownFields() {
        return Set.of("member_key", "code", "service_date", "received_date", "note");
    }

    @Override
    public FeedParseResult parse(JsonNode record, FeedRecordContext context) {
        if (!record.isObject()) {
            return new FeedParseResult.Rejected("NOT_AN_OBJECT", null);
        }
        try {
            return new FeedParseResult.Accepted(read(new JsonFieldReader(record), context));
        } catch (JsonFieldReader.FieldProblem problem) {
            return problem.toRejection();
        }
    }

    private static ClaimEvent read(JsonFieldReader fields, FeedRecordContext context) {
        String memberKey = VeridianMemberFeedAdapter.memberKey(fields);
        String code = fields.text("code");
        LocalDate serviceDate = fields.date("service_date");
        LocalDate receivedDate = fields.date("received_date");
        if (serviceDate.isAfter(receivedDate)) {
            throw new JsonFieldReader.FieldProblem("SERVICE_AFTER_RECEIVED", "service_date");
        }

        String note = fields.text("note");
        if (!note.equals(CLOSES_GAP) && !note.equals(INFORMATIONAL)) {
            throw fields.invalid("note");
        }
        boolean closesGap = note.equals(CLOSES_GAP);
        CareMeasure measure = CareMeasure.fromCode(code).orElse(null);
        if (closesGap && measure == null) {
            throw fields.invalid("code");
        }
        return new ClaimEvent(memberKey, context.contentHash(), measure, serviceDate, receivedDate, closesGap);
    }
}
