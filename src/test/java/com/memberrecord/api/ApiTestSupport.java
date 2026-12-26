package com.memberrecord.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Shared helpers. Tests talk to the service over HTTP, as an agent would. */
abstract class ApiTestSupport extends PostgresIntegrationTest {

    static final ObjectMapper JSON = new ObjectMapper();

    record Reply(int status, JsonNode body, String text) {
    }

    @BeforeEach
    void emptyDatabase() {
        jdbc.execute("TRUNCATE ingest_runs, raw_events, dead_letters, golden_members, member_gaps, "
                + "contact_outcomes, worklist_entries, audit_logs");
    }

    Reply postJson(String key, String path, String body) throws Exception {
        return send(post(path).header("X-API-Key", key).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    Reply getJson(String key, String path) throws Exception {
        return send(get(path).header("X-API-Key", key));
    }

    Reply send(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        String text = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        JsonNode body = text.startsWith("{") || text.startsWith("[") ? JSON.readTree(text) : null;
        return new Reply(response.getStatus(), body, text);
    }

    Reply lookup(String key, String memberKey) throws Exception {
        return postJson(key, "/v1/members/lookup", "{\"member_key\":\"" + memberKey + "\"}");
    }

    Reply outcome(String idempotencyKey, String memberKey, String outcome, String occurredAt) throws Exception {
        return send(post("/v1/outcomes").header("X-API-Key", KEY).header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"member_key\":\"" + memberKey + "\",\"outcome\":\"" + outcome
                        + "\",\"occurred_at\":\"" + occurredAt + "\"}"));
    }

    static String file(String name) throws Exception {
        return Files.readString(Path.of("sample-data", name));
    }

    static final List<String> SUPPLIED_FILES = List.of("members_page_1.json", "members_page_2.json",
            "members_page_3.json", "members_page_4.json", "members_page_5.json", "recent_claims.json");

    Reply load(String fileName) throws Exception {
        return postJson(KEY, fileName.startsWith("members") ? "/v1/ingest/members" : "/v1/ingest/claims",
                file(fileName));
    }

    /** Everything that matters about the merged result, and nothing about when it was written. */
    List<String> goldenState() {
        List<String> state = new java.util.ArrayList<>(jdbc.queryForList(
                "SELECT member_key || ' ' || fingerprint FROM golden_members ORDER BY 1", String.class));
        state.addAll(jdbc.queryForList("SELECT member_key || ' ' || measure || ' ' || status || ' ' || evidence_date "
                + "FROM member_gaps ORDER BY 1", String.class));
        state.addAll(jdbc.queryForList("SELECT member_key || ' ' || status || ' ' || score "
                + "FROM worklist_entries ORDER BY 1", String.class));
        return state;
    }

    static String members(String snapshotDate, String... records) {
        return "{\"snapshot_date\":\"" + snapshotDate + "\",\"data\":[" + String.join(",", records) + "]}";
    }

    static String claims(String... records) {
        return "{\"data\":[" + String.join(",", records) + "]}";
    }

    static String member(String key, String phone, String... gaps) {
        String listed = gaps.length == 0 ? "" : "\"" + String.join("\",\"", gaps) + "\"";
        return """
                {"member_key":"%s","first_name":"Testname","last_name":"Surnametest","sex":"F","birth_year":1960,
                 "preferred_language":"en","phone":"%s","care_manager":"Ito M.","risk_level":"High",
                 "open_gaps":[%s],"last_contact_at":null,"last_contact_outcome":null,
                 "contact_prefs":{"phone":true,"sms":false,"do_not_contact":false},"deceased_date":null}
                """.formatted(key, phone, listed);
    }

    static String claim(String key, String code, String service, String received, String note) {
        return """
                {"member_key":"%s","code":"%s","service_date":"%s","received_date":"%s","note":"%s"}
                """.formatted(key, code, service, received, note);
    }
}
