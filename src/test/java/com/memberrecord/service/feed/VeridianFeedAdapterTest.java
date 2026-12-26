package com.memberrecord.service.feed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.memberrecord.domain.DataIssue;
import com.memberrecord.domain.MemberSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class VeridianFeedAdapterTest {

    private static final FeedRecordContext CONTEXT = new FeedRecordContext(LocalDate.parse("2026-12-09"), "hash");
    private static final String MEMBER = """
            {"member_key":"M-001","first_name":" Ana ","last_name":"Test","sex":"F","birth_year":1960,
             "preferred_language":"es","phone":"(713) 555-0100","care_manager":"Ito M.","risk_level":"Very High",
             "open_gaps":["CBP"],"last_contact_at":"2026-12-02T10:50:00-05:00","last_contact_outcome":"reached",
             "contact_prefs":{"phone":true,"sms":false,"do_not_contact":false},"deceased_date":null}
            """;
    private static final String CLAIM = """
            {"member_key":"M-001","code":"COL-E","service_date":"2026-12-12","received_date":"2026-12-13",
             "note":"closes_gap"}
            """;

    private static JsonNode json(String text) {
        try {
            return new ObjectMapper().readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static MemberSnapshot accepted(String text) {
        FeedParseResult result = new VeridianMemberFeedAdapter().parse(json(text), CONTEXT);
        assertThat(result).isInstanceOf(FeedParseResult.Accepted.class);
        return (MemberSnapshot) ((FeedParseResult.Accepted) result).event();
    }

    private static FeedParseResult.Rejected rejected(FeedAdapter adapter, String text) {
        FeedParseResult result = adapter.parse(json(text), CONTEXT);
        assertThat(result).isInstanceOf(FeedParseResult.Rejected.class);
        return (FeedParseResult.Rejected) result;
    }

    @Test
    void cleansValuesAndConvertsTimesToUtc() {
        MemberSnapshot member = accepted(MEMBER);
        assertThat(member.firstName()).isEqualTo("Ana");
        assertThat(member.phone()).isEqualTo("+17135550100");
        assertThat(member.lastContactAt()).isEqualTo(Instant.parse("2026-12-02T15:50:00Z"));
        assertThat(member.issues()).isEmpty();
    }

    @Test
    void keepsAMemberWithAnUnusablePhoneAndSaysWhy() {
        assertThat(accepted(MEMBER.replace("(713) 555-0100", "N/A")).issues())
                .containsExactly(DataIssue.MISSING_PHONE);
        assertThat(accepted(MEMBER.replace("(713) 555-0100", "")).issues())
                .containsExactly(DataIssue.MISSING_PHONE);
        for (String bad : new String[] {"5550100", "(713) 555-01", "000-000-0000"}) {
            MemberSnapshot member = accepted(MEMBER.replace("(713) 555-0100", bad));
            assertThat(member.phone()).isNull();
            assertThat(member.issues()).containsExactly(DataIssue.INVALID_PHONE);
        }
    }

    @Test
    void flagsContactsDatedAfterTheExport() {
        assertThat(accepted(MEMBER.replace("2026-12-02T10:50:00-05:00", "2026-12-18T06:00:00Z")).issues())
                .containsExactly(DataIssue.CONTACT_AFTER_SNAPSHOT);
        assertThat(accepted(MEMBER.replace("2026-12-02T10:50:00-05:00", "2026-12-09T23:59:59Z")).issues()).isEmpty();
    }

    @Test
    void refusesContractChangesAndNamesTheField() {
        FeedAdapter adapter = new VeridianMemberFeedAdapter();
        assertThat(rejected(adapter, MEMBER.replace("\"birth_year\"", "\"year_of_birth\"")))
                .isEqualTo(new FeedParseResult.Rejected("MISSING_FIELD", "birth_year"));
        assertThat(rejected(adapter, MEMBER.replace("\"do_not_contact\":false", "\"do_not_contact\":\"no\"")))
                .isEqualTo(new FeedParseResult.Rejected("INVALID_VALUE", "contact_prefs.do_not_contact"));
        assertThat(rejected(adapter, MEMBER.replace("[\"CBP\"]", "[\"NEW-M\"]")).field()).isEqualTo("open_gaps");
        assertThat(rejected(adapter, MEMBER.replace("-05:00", "")).field()).isEqualTo("last_contact_at");
        assertThat(rejected(adapter, "[]").reason()).isEqualTo("NOT_AN_OBJECT");
    }

    @Test
    void refusesClaimsItCannotTrust() {
        FeedAdapter adapter = new VeridianClaimFeedAdapter();
        assertThat(adapter.parse(json(CLAIM), CONTEXT)).isInstanceOf(FeedParseResult.Accepted.class);
        assertThat(rejected(adapter, CLAIM.replace("closes_gap", "reversed")).field()).isEqualTo("note");
        assertThat(rejected(adapter, CLAIM.replace("COL-E", "AWV")).field()).isEqualTo("code");
        assertThat(rejected(adapter, CLAIM.replace("2026-12-12", "2026-12-14")).reason())
                .isEqualTo("SERVICE_AFTER_RECEIVED");
    }
}
