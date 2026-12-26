package com.memberrecord.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the real export files through the service and checks the totals in the README. */
class SampleDataIngestTest extends ApiTestSupport {

    @Test
    void loadsEveryRecordOnce() throws Exception {
        for (String file : SUPPLIED_FILES) {
            Reply reply = load(file);
            assertThat(reply.status()).isEqualTo(200);
            assertThat(reply.body().get("status").asText()).isEqualTo("COMPLETED");
        }

        JsonNode status = getJson(KEY, "/v1/admin/status").body();
        assertThat(status.at("/totals/golden_members").asInt()).isEqualTo(112);
        assertThat(status.at("/totals/member_events").asInt()).isEqualTo(112);
        assertThat(status.at("/totals/claim_events").asInt()).isEqualTo(8);
        assertThat(status.at("/worklist/callable").asInt()).isEqualTo(82);
        assertThat(status.at("/worklist/needs_contact_info").asInt()).isEqualTo(20);
        assertThat(status.at("/worklist/excluded").asInt()).isEqualTo(10);
        assertThat(status.at("/open_gaps/CBP").asInt()).isEqualTo(88);
        assertThat(status.at("/open_gaps/COL-E").asInt()).isEqualTo(58);
        assertThat(status.at("/open_gaps/BCS-E").asInt()).isEqualTo(20);
        assertThat(status.at("/data_issues/MISSING_PHONE").asInt()).isEqualTo(2);
        assertThat(status.at("/data_issues/INVALID_PHONE").asInt()).isEqualTo(3);
        assertThat(status.at("/data_issues/CONTACT_AFTER_SNAPSHOT").asInt()).isEqualTo(2);
        assertThat(status.at("/data_issues/CONTRADICTORY_CONTACT_PREFS").asInt()).isEqualTo(5);
    }

    @Test
    void loadingTheSameFilesAgainChangesNothing() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        List<String> before = goldenState();

        for (String file : SUPPLIED_FILES) {
            JsonNode again = load(file).body();
            assertThat(again.get("new_events").asInt()).isZero();
            assertThat(again.get("duplicates").asInt()).isEqualTo(again.get("received").asInt());
            assertThat(again.get("members_changed").asInt()).isZero();
        }
        assertThat(goldenState()).isEqualTo(before);
    }

    @Test
    void anyLoadOrderGivesTheSameResult() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        List<String> expected = goldenState();
        assertThat(expected).isNotEmpty();

        for (int seed = 0; seed < 5; seed++) {
            emptyDatabase();
            List<String> files = new ArrayList<>(SUPPLIED_FILES);
            files.addAll(SUPPLIED_FILES.subList(0, 3));
            Collections.shuffle(files, new Random(seed));
            for (String file : files) {
                load(file);
            }
            assertThat(goldenState()).as("order from seed %d", seed).isEqualTo(expected);
        }
    }

    @Test
    void claimClosesAGapThatTheExportStillLists() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }

        JsonNode member = lookup(KEY, "SYN-M-757701").body();
        assertThat(member.at("/gaps/0/measure").asText()).isEqualTo("BCS-E");
        assertThat(member.at("/gaps/0/status").asText()).isEqualTo("closed");
        assertThat(member.at("/gaps/0/evidence").asText()).isEqualTo("claim");
        assertThat(member.at("/gaps/1/status").asText()).isEqualTo("open");
        assertThat(member.get("phone").asText()).isEqualTo("+17135550101");
    }

    @Test
    void worklistIsRankedAndNeverListsSomeoneWeMustNotCall() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }

        JsonNode list = getJson(KEY, "/v1/worklist?size=200").body();
        assertThat(list.get("as_of").asText()).isEqualTo("2026-12-15");
        assertThat(list.get("total").asInt()).isEqualTo(82);
        assertThat(list.get("items")).hasSize(82);

        List<String> keys = new ArrayList<>();
        int previous = Integer.MAX_VALUE;
        for (JsonNode item : list.get("items")) {
            assertThat(item.get("score").asInt()).isLessThanOrEqualTo(previous);
            previous = item.get("score").asInt();
            assertThat(item.get("phone").asText()).startsWith("+1");
            assertThat(item.get("reasons")).isNotEmpty();
            keys.add(item.get("member_key").asText());
        }
        // Opted out, including the ones whose export also says phone=true.
        assertThat(keys).doesNotContain("SYN-M-412739", "SYN-M-111248", "SYN-M-016356", "SYN-M-709687",
                "SYN-M-278386", "SYN-M-763560", "SYN-M-050464", "SYN-M-147250");
        // Last remaining gap closed by a claim.
        assertThat(keys).doesNotContain("SYN-M-141557", "SYN-M-355115");
    }

    @Test
    void worklistCanBeFilteredAndPaged() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        JsonNode all = getJson(KEY, "/v1/worklist?size=200").body().get("items");
        JsonNode second = getJson(KEY, "/v1/worklist?size=10&page=1").body().get("items");
        assertThat(second.get(0)).isEqualTo(all.get(10));

        JsonNode filtered = getJson(KEY, "/v1/worklist?size=200&measure=BCS-E&care_manager=Jackson D.").body();
        int expected = 0;
        for (JsonNode item : all) {
            if (item.get("care_manager").asText().equals("Jackson D.")
                    && item.get("open_gaps").toString().contains("BCS-E")) {
                expected++;
            }
        }
        assertThat(expected).isPositive();
        assertThat(filtered.get("total").asInt()).isEqualTo(expected);
        assertThat(filtered.get("items")).hasSize(expected);
    }

    @Test
    void searchesByCareManager() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        JsonNode page = getJson(KEY, "/v1/members?care_manager=Brooks T.&size=5").body();
        assertThat(page.get("total").asInt()).isEqualTo(20);
        assertThat(page.get("items")).hasSize(5);
        page.get("items").forEach(m -> assertThat(m.get("care_manager").asText()).isEqualTo("Brooks T."));
    }
}
