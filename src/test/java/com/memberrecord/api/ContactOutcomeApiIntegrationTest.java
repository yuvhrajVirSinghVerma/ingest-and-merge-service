package com.memberrecord.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContactOutcomeApiIntegrationTest extends ApiTestSupport {

    private static final String MEMBER = "SYN-M-757701";

    @BeforeEach
    void loadSuppliedFiles() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
    }

    private JsonNode worklistItem() throws Exception {
        for (JsonNode item : getJson(KEY, "/v1/worklist?size=200").body().get("items")) {
            if (item.get("member_key").asText().equals(MEMBER)) {
                return item;
            }
        }
        return null;
    }

    @Test
    void aCallLowersThePriorityButDoesNotCloseTheGap() throws Exception {
        assertThat(worklistItem().get("score").asInt()).isEqualTo(50);

        assertThat(outcome("call-0001", MEMBER, "reached", "2026-12-15T14:30:00Z").status()).isEqualTo(201);

        JsonNode after = worklistItem();
        assertThat(after.get("score").asInt()).isEqualTo(40);
        assertThat(after.get("last_contact_outcome").asText()).isEqualTo("reached");
        assertThat(after.get("open_gaps").toString()).isEqualTo("[\"CBP\",\"COL-E\"]");
    }

    @Test
    void aRetryIsSavedOnce() throws Exception {
        Reply first = outcome("call-0001", MEMBER, "voicemail", "2026-12-15T14:30:00Z");
        Reply retry = outcome("call-0001", MEMBER, "voicemail", "2026-12-15T14:30:00Z");

        assertThat(first.status()).isEqualTo(201);
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.body().get("replayed").asBoolean()).isTrue();
        assertThat(retry.body().get("outcome_id")).isEqualTo(first.body().get("outcome_id"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM contact_outcomes", Integer.class)).isEqualTo(1);
    }

    @Test
    void reusingAKeyForADifferentCallIsAConflict() throws Exception {
        outcome("call-0001", MEMBER, "voicemail", "2026-12-15T14:30:00Z");
        Reply other = outcome("call-0001", MEMBER, "reached", "2026-12-15T14:30:00Z");

        assertThat(other.status()).isEqualTo(409);
        assertThat(other.body().at("/error/code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void anOptOutDuringACallRemovesTheMemberAtOnceAndSurvivesAReload() throws Exception {
        outcome("call-0001", MEMBER, "opted_out", "2026-12-15T14:30:00Z");
        assertThat(worklistItem()).isNull();

        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        postJson(KEY, "/v1/ingest/rebuild", "");
        assertThat(worklistItem()).isNull();
        JsonNode member = lookup(KEY, MEMBER).body();
        assertThat(member.at("/contact/status_reason").asText()).isEqualTo("OPTED_OUT");
        assertThat(member.get("phone").isNull()).isTrue();
    }

    @Test
    void aWrongNumberMovesTheMemberToTheContactInfoList() throws Exception {
        outcome("call-0001", MEMBER, "wrong_number", "2026-12-15T14:30:00Z");

        assertThat(worklistItem()).isNull();
        JsonNode list = getJson(KEY, "/v1/worklist?status=needs_contact_info&size=200").body();
        assertThat(list.get("total").asInt()).isEqualTo(21);
        list.get("items").forEach(i -> assertThat(i.get("phone").isNull()).isTrue());
    }

    @Test
    void anOutcomeRecordedLateDoesNotOverrideANewerOne() throws Exception {
        outcome("call-0002", MEMBER, "reached", "2026-12-15T14:30:00Z");
        outcome("call-0001", MEMBER, "wrong_number", "2026-12-14T14:30:00Z");

        assertThat(worklistItem().get("last_contact_outcome").asText()).isEqualTo("reached");
    }

    @Test
    void badRequestsAreRefusedWithAReason() throws Exception {
        assertThat(outcome("call-0001", "SYN-M-000000", "reached", "2026-12-15T14:30:00Z").status()).isEqualTo(404);
        assertThat(outcome("call-0001", MEMBER, "maybe", "2026-12-15T14:30:00Z").status()).isEqualTo(400);
        assertThat(outcome("call-0001", MEMBER, "reached", "2026-12-15T14:30:00").status()).isEqualTo(400);
        assertThat(outcome("call-0001", MEMBER, "reached", "2099-01-01T00:00:00Z").status()).isEqualTo(400);
        assertThat(outcome("short", MEMBER, "reached", "2026-12-15T14:30:00Z").status()).isEqualTo(400);
        assertThat(postJson(KEY, "/v1/outcomes", "{\"member_key\":\"" + MEMBER
                + "\",\"outcome\":\"reached\",\"occurred_at\":\"2026-12-15T14:30:00Z\"}").body()
                .at("/error/code").asText()).isEqualTo("INVALID_IDEMPOTENCY_KEY");

        Reply incomplete = postJson(KEY, "/v1/outcomes", "{\"member_key\":\"" + MEMBER + "\"}");
        assertThat(incomplete.status()).isEqualTo(400);
        assertThat(incomplete.body().at("/error/message").asText()).contains("occurredAt, outcome");
        assertThat(incomplete.text()).doesNotContain(MEMBER);
    }
}
