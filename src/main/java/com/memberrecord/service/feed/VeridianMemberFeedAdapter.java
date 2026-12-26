package com.memberrecord.service.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.FeedType;
import com.memberrecord.domain.MemberSnapshot;
import com.memberrecord.domain.RiskLevel;
import com.memberrecord.util.PhoneNumberNormalizer;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Reads members from Veridian's {@code GET /v1/members} export. */
@Component
public class VeridianMemberFeedAdapter implements FeedAdapter {

    public static final String SOURCE = "veridian";
    static final Pattern MEMBER_KEY = Pattern.compile("[A-Za-z0-9-]{3,64}");

    private static final Set<String> KNOWN = Set.of(
            "member_key", "first_name", "last_name", "sex", "birth_year", "preferred_language", "phone",
            "care_manager", "risk_level", "open_gaps", "last_contact_at", "last_contact_outcome",
            "contact_prefs", "contact_prefs.phone", "contact_prefs.sms", "contact_prefs.do_not_contact",
            "deceased_date");

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public FeedType feed() {
        return FeedType.MEMBERS;
    }

    @Override
    public boolean needsSnapshotDate() {
        return true;
    }

    @Override
    public Set<String> knownFields() {
        return KNOWN;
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

    private static MemberSnapshot read(JsonFieldReader fields, FeedRecordContext context) {
        Set<DataIssue> issues = EnumSet.noneOf(DataIssue.class);

        String rawPhone = fields.optionalText("phone");
        String phone = PhoneNumberNormalizer.normalise(rawPhone).orElse(null);
        if (phone == null) {
            issues.add(PhoneNumberNormalizer.isMissing(rawPhone) ? DataIssue.MISSING_PHONE : DataIssue.INVALID_PHONE);
        }

        JsonFieldReader prefs = fields.object("contact_prefs");
        boolean phoneAllowed = prefs.bool("phone");
        boolean smsAllowed = prefs.bool("sms");
        boolean doNotContact = prefs.bool("do_not_contact");
        if (doNotContact && (phoneAllowed || smsAllowed)) {
            issues.add(DataIssue.CONTRADICTORY_CONTACT_PREFS);
        }

        Instant lastContactAt = fields.optionalInstant("last_contact_at");
        if (lastContactAt != null && isAfter(lastContactAt, context.snapshotDate())) {
            issues.add(DataIssue.CONTACT_AFTER_SNAPSHOT);
        }

        return new MemberSnapshot(
                memberKey(fields),
                context.snapshotDate(),
                context.contentHash(),
                fields.text("first_name"),
                fields.text("last_name"),
                fields.optionalText("sex"),
                fields.optionalInt("birth_year"),
                fields.optionalText("preferred_language"),
                phone,
                fields.optionalText("care_manager"),
                RiskLevel.fromLabel(fields.text("risk_level")).orElseThrow(() -> fields.invalid("risk_level")),
                openGaps(fields),
                lastContactAt,
                outcome(fields),
                phoneAllowed,
                smsAllowed,
                doNotContact,
                fields.optionalDate("deceased_date"),
                Collections.unmodifiableSet(issues));
    }

    static String memberKey(JsonFieldReader fields) {
        String key = fields.text("member_key");
        if (!MEMBER_KEY.matcher(key).matches()) {
            throw fields.invalid("member_key");
        }
        return key;
    }

    private static Set<CareMeasure> openGaps(JsonFieldReader fields) {
        Set<CareMeasure> gaps = EnumSet.noneOf(CareMeasure.class);
        for (JsonNode code : fields.array("open_gaps")) {
            // An unknown measure is a contract change, so fail instead of quietly dropping a gap.
            gaps.add(CareMeasure.fromCode(code.asText()).orElseThrow(() -> fields.invalid("open_gaps")));
        }
        return Collections.unmodifiableSet(gaps);
    }

    private static ContactOutcome outcome(JsonFieldReader fields) {
        String code = fields.optionalText("last_contact_outcome");
        return code == null ? null
                : ContactOutcome.fromCode(code).orElseThrow(() -> fields.invalid("last_contact_outcome"));
    }

    private static boolean isAfter(Instant contact, LocalDate snapshotDate) {
        return !contact.isBefore(snapshotDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
    }
}
