package com.memberrecord.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TodayListApiIntegrationTest extends ApiTestSupport {

    @BeforeEach
    void loadSuppliedFiles() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
    }

    private JsonNode today() throws Exception {
        Reply reply = getJson(KEY, "/v1/worklist/today");
        assertThat(reply.status()).isEqualTo(200);
        return reply.body();
    }

    private static List<String> keys(JsonNode list) {
        List<String> keys = new ArrayList<>();
        list.get("items").forEach(item -> keys.add(item.get("member_key").asText()));
        return keys;
    }

    @Test
    void returnsTwentyCallableMembersWithTenExtraPointsPerOpenGap() throws Exception {
        Map<String, JsonNode> callable = new HashMap<>();
        getJson(KEY, "/v1/worklist?size=200").body().get("items")
                .forEach(item -> callable.put(item.get("member_key").asText(), item));

        JsonNode list = today();
        assertThat(list.get("days_left").asInt()).isEqualTo(16);
        assertThat(list.get("year_end_weighting_applied").asBoolean()).isTrue();
        assertThat(list.get("items")).hasSize(20);
        int previous = Integer.MAX_VALUE;
        for (JsonNode item : list.get("items")) {
            JsonNode normal = callable.get(item.get("member_key").asText());
            assertThat(normal).as("only callable members").isNotNull();
            int score = item.get("score").asInt();
            assertThat(score).isEqualTo(normal.get("score").asInt() + 10 * item.get("open_gaps").size());
            assertThat(score).isLessThanOrEqualTo(previous);
            assertThat(item.get("reasons").toString()).contains("Measure year ends in 16 days");
            previous = score;
        }
    }

    @Test
    void readingItLeavesTheExistingWorklistUnchanged() throws Exception {
        String before = getJson(KEY, "/v1/worklist?size=200").text();
        List<String> state = goldenState();

        today();

        assertThat(getJson(KEY, "/v1/worklist?size=200").text()).isEqualTo(before);
        assertThat(goldenState()).isEqualTo(state);
    }

    @Test
    void someoneCalledTodayMakesRoomForTheNextMember() throws Exception {
        List<String> before = keys(today());
        String first = before.get(0);

        outcome("call-0001", first, "voicemail", "2026-12-15T14:30:00Z");

        List<String> after = keys(today());
        assertThat(after).hasSize(20).doesNotContain(first);
        assertThat(after.subList(0, 19)).isEqualTo(before.subList(1, 20));
    }

    @Test
    void anOptOutLeavesTheListAtOnce() throws Exception {
        String first = keys(today()).get(0);
        outcome("call-0001", first, "opted_out", "2026-12-14T14:30:00Z");
        assertThat(keys(today())).hasSize(20).doesNotContain(first);
    }

    @Test
    void aGapFromAnEarlierMeasureYearGetsNoExtraPoints() throws Exception {
        emptyDatabase();
        postJson(KEY, "/v1/ingest/members", members("2025-12-09", member("SYN-M-000001", "(713) 555-0101", "CBP")));

        JsonNode item = today().at("/items/0");
        assertThat(item.get("score").asInt()).isEqualTo(60);
        assertThat(item.get("reasons").toString()).doesNotContain("Measure year ends");
    }

    @Test
    void anotherTenantSeesOnlyItsOwnMembersAndFewerThanTwentyIsFine() throws Exception {
        assertThat(getJson(OTHER_KEY, "/v1/worklist/today").body().get("items")).isEmpty();
        assertThat(getJson("wrong-key", "/v1/worklist/today").status()).isEqualTo(401);
    }
}
