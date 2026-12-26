package com.memberrecord.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.memberrecord.util.ContentHasher;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class IngestApiIntegrationTest extends ApiTestSupport {

    private static final String MEMBERS = "/v1/ingest/members";
    private static final String CLAIMS = "/v1/ingest/claims";

    @Test
    void anOlderFileThatArrivesLateDoesNotReplaceNewerData() throws Exception {
        postJson(KEY, MEMBERS, members("2026-12-09", member("M-001", "(713) 555-0199", "CBP")));
        Reply late = postJson(KEY, MEMBERS, members("2026-11-09", member("M-001", "(713) 555-0100", "CBP")));

        assertThat(late.body().get("new_events").asInt()).isEqualTo(1);
        assertThat(lookup(KEY, "M-001").body().get("phone").asText()).isEqualTo("+17135550199");
    }

    @Test
    void aValueThatChangesBackIsNotMistakenForADuplicate() throws Exception {
        postJson(KEY, MEMBERS, members("2026-10-09", member("M-001", "(713) 555-0100", "CBP")));
        postJson(KEY, MEMBERS, members("2026-11-09", member("M-001", "(713) 555-0199", "CBP")));
        Reply back = postJson(KEY, MEMBERS, members("2026-12-09", member("M-001", "(713) 555-0100", "CBP")));

        assertThat(back.body().get("new_events").asInt()).isEqualTo(1);
        assertThat(lookup(KEY, "M-001").body().get("phone").asText()).isEqualTo("+17135550100");
    }

    @Test
    void aClaimThatArrivesBeforeItsMemberIsAppliedLater() throws Exception {
        Reply claim = postJson(KEY, CLAIMS,
                claims(claim("M-001", "COL-E", "2026-12-10", "2026-12-12", "closes_gap")));
        assertThat(claim.status()).isEqualTo(200);
        assertThat(lookup(KEY, "M-001").status()).isEqualTo(404);

        postJson(KEY, MEMBERS, members("2026-12-09", member("M-001", "(713) 555-0100", "COL-E", "CBP")));

        JsonNode worklist = getJson(KEY, "/v1/worklist").body();
        assertThat(worklist.at("/items/0/open_gaps").toString()).isEqualTo("[\"CBP\"]");
    }

    @Test
    void oneBadRecordIsSetAsideAndTheRestLoad() throws Exception {
        String bad = member("M-002", "(713) 555-0101", "CBP").replace("\"High\"", "\"Extreme\"");
        String body = members("2026-12-09", member("M-001", "(713) 555-0100", "CBP"), bad);

        JsonNode first = postJson(KEY, MEMBERS, body).body();
        assertThat(first.get("status").asText()).isEqualTo("COMPLETED_WITH_WARNINGS");
        assertThat(first.get("new_events").asInt()).isEqualTo(1);
        assertThat(first.get("rejected").asInt()).isEqualTo(1);
        assertThat(first.at("/rejections/0/index").asInt()).isEqualTo(1);
        assertThat(first.at("/rejections/0/field").asText()).isEqualTo("risk_level");

        postJson(KEY, MEMBERS, body);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dead_letters", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT seen_count FROM dead_letters", Integer.class)).isEqualTo(2);
    }

    @Test
    void theSameBadRecordTwiceInOneFileIsKeptOnce() throws Exception {
        String bad = member("M-002", "(713) 555-0101", "CBP").replace("\"High\"", "\"Extreme\"");
        Reply reply = postJson(KEY, MEMBERS, members("2026-12-09", bad, bad));

        assertThat(reply.body().get("rejected").asInt()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dead_letters", Integer.class)).isEqualTo(1);
    }

    @Test
    void replayLoadsADeadLetterOnceItCanBeRead() throws Exception {
        String bad = member("M-002", "(713) 555-0101", "CBP").replace("\"High\"", "\"Extreme\"");
        postJson(KEY, MEMBERS, members("2026-12-09", bad));
        assertThat(postJson(KEY, "/v1/ingest/dead-letters/replay", "").body().at("/0/rejected").asInt()).isEqualTo(1);

        // Stands in for an adapter fix: the stored record becomes readable.
        String readable = member("M-002", "(713) 555-0101", "CBP");
        jdbc.update("UPDATE dead_letters SET payload = ?::jsonb, payload_hash = ?", readable,
                ContentHasher.ofJson(JSON.readTree(readable)));

        assertThat(postJson(KEY, "/v1/ingest/dead-letters/replay", "").body().at("/0/new_events").asInt()).isEqualTo(1);
        assertThat(lookup(KEY, "M-002").status()).isEqualTo(200);
        assertThat(postJson(KEY, "/v1/ingest/dead-letters/replay", "").body()).isEmpty();
    }

    @Test
    void aRenamedFieldFailsLoudlyAndKeepsTheLastGoodRecord() throws Exception {
        postJson(KEY, MEMBERS, members("2026-11-09", member("M-001", "(713) 555-0100", "CBP")));

        String renamed = member("M-001", "(713) 555-0199", "CBP").replace("\"phone\":\"(713)", "\"phone_number\":\"(713)");
        Reply reply = postJson(KEY, MEMBERS, members("2026-12-09", renamed));

        assertThat(reply.status()).isEqualTo(422);
        assertThat(reply.body().get("status").asText()).isEqualTo("REJECTED");
        assertThat(reply.body().at("/rejections/0/reason").asText()).isEqualTo("MISSING_FIELD");
        assertThat(reply.body().at("/rejections/0/field").asText()).isEqualTo("phone");
        assertThat(reply.body().get("unknown_fields").toString()).isEqualTo("[\"phone_number\"]");
        assertThat(lookup(KEY, "M-001").body().get("phone").asText()).isEqualTo("+17135550100");
    }

    @Test
    void aNewFieldIsKeptAndReported() throws Exception {
        String extra = member("M-001", "(713) 555-0100", "CBP").replace("\"sms\":false", "\"sms\":false,\"email\":true");
        JsonNode reply = postJson(KEY, MEMBERS, members("2026-12-09", extra)).body();

        assertThat(reply.get("status").asText()).isEqualTo("COMPLETED_WITH_WARNINGS");
        assertThat(reply.get("unknown_fields").toString()).isEqualTo("[\"contact_prefs.email\"]");
        assertThat(jdbc.queryForObject("SELECT payload->'contact_prefs'->>'email' FROM raw_events", String.class))
                .isEqualTo("true");
    }

    @Test
    void sendingTheSameFileInParallelStoresItOnce() throws Exception {
        String body = file("members_page_1.json");
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<Future<Reply>> replies = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                replies.add(pool.submit(() -> postJson(KEY, MEMBERS, body)));
            }
            int created = 0;
            for (Future<Reply> reply : replies) {
                assertThat(reply.get().status()).isEqualTo(200);
                created += reply.get().body().get("new_events").asInt();
            }
            assertThat(created).isEqualTo(25);
        } finally {
            pool.shutdown();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM golden_members", Integer.class)).isEqualTo(25);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs", Integer.class)).isEqualTo(25);
    }

    /**
     * Without the tenant lock, a member load and a claim load can each miss the other's
     * uncommitted events, and a gap that should be closed stays open.
     */
    @Test
    void membersAndClaimsLoadedAtTheSameMomentStillMergeFully() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        List<String> expected = goldenState();

        ExecutorService pool = Executors.newFixedThreadPool(SUPPLIED_FILES.size());
        try {
            for (int round = 0; round < 20; round++) {
                emptyDatabase();
                CyclicBarrier together = new CyclicBarrier(SUPPLIED_FILES.size());
                List<Future<Reply>> replies = new ArrayList<>();
                for (String file : SUPPLIED_FILES) {
                    replies.add(pool.submit(() -> {
                        together.await();
                        return load(file);
                    }));
                }
                for (Future<Reply> reply : replies) {
                    assertThat(reply.get().status()).isEqualTo(200);
                }
                assertThat(goldenState()).as("round %d", round).isEqualTo(expected);
            }
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void rebuildFromStoredEventsGivesTheSameRecords() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        List<String> before = goldenState();
        jdbc.update("UPDATE golden_members SET phone = NULL, fingerprint = 'stale' WHERE member_key = 'SYN-M-757701'");
        jdbc.update("DELETE FROM member_gaps WHERE member_key = 'SYN-M-757701'");

        JsonNode result = postJson(KEY, "/v1/ingest/rebuild", "").body();

        assertThat(result.get("members_checked").asInt()).isEqualTo(112);
        assertThat(result.get("members_changed").asInt()).isEqualTo(1);
        assertThat(goldenState()).isEqualTo(before);
    }

    @Test
    void aFileWithoutTheRightShapeIsRefused() throws Exception {
        assertThat(postJson(KEY, MEMBERS, "{\"data\":[]}").body().at("/error/code").asText())
                .isEqualTo("INVALID_ENVELOPE");
        assertThat(postJson(KEY, MEMBERS, "{\"snapshot_date\":\"2026-12-09\"}").status()).isEqualTo(400);
        Reply broken = postJson(KEY, MEMBERS, "{\"snapshot_date\": Testname");
        assertThat(broken.status()).isEqualTo(400);
        assertThat(broken.body().at("/error/code").asText()).isEqualTo("INVALID_JSON");
        assertThat(broken.text()).doesNotContain("Testname");
    }
}
