package com.memberrecord.api;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;

import java.net.URI;
import java.util.Base64;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class SecurityAndPrivacyIntegrationTest extends ApiTestSupport {

    @Test
    void everythingButHealthNeedsAKey() throws Exception {
        assertThat(send(get("/v1/worklist")).status()).isEqualTo(401);
        assertThat(getJson("wrong-key-wrong-key-wrong-key", "/v1/worklist").status()).isEqualTo(401);
        assertThat(send(get("/admin")).status()).isEqualTo(401);
        assertThat(send(get(URI.create("/swagger-ui/../v1/worklist"))).status()).isEqualTo(401);
        assertThat(send(get("/healthz")).status()).isEqualTo(200);
        assertThat(send(get("/readyz")).status()).isEqualTo(200);
    }

    @Test
    void tenantsWithTheSameMemberKeyNeverSeeEachOther() throws Exception {
        postJson(KEY, "/v1/ingest/members", members("2026-12-09", member("M-001", "(713) 555-0100", "CBP")));
        assertThat(lookup(OTHER_KEY, "M-001").status()).isEqualTo(404);
        assertThat(getJson(OTHER_KEY, "/v1/worklist").body().get("total").asInt()).isZero();

        postJson(OTHER_KEY, "/v1/ingest/members", members("2026-12-10", member("M-001", "(713) 555-0199", "COL-E")));
        postJson(OTHER_KEY, "/v1/ingest/claims",
                claims(claim("M-001", "CBP", "2026-12-10", "2026-12-12", "closes_gap")));

        assertThat(lookup(KEY, "M-001").body().get("phone").asText()).isEqualTo("+17135550100");
        assertThat(lookup(OTHER_KEY, "M-001").body().get("phone").asText()).isEqualTo("+17135550199");
        assertThat(getJson(KEY, "/v1/worklist").body().at("/items/0/open_gaps").toString()).isEqualTo("[\"CBP\"]");
        assertThat(getJson(KEY, "/v1/admin/status").body().at("/totals/claim_events").asInt()).isZero();
    }

    @Test
    void wrongMethodsAndContentTypesGetAClearError() throws Exception {
        Reply wrongMethod = getJson(KEY, "/v1/outcomes");
        assertThat(wrongMethod.status()).isEqualTo(405);
        assertThat(wrongMethod.body().at("/error/request_id").asText()).isNotBlank();
        assertThat(send(post("/v1/ingest/members").header("X-API-Key", KEY)
                .contentType(MediaType.TEXT_PLAIN).content("x")).status()).isEqualTo(415);
    }

    @Test
    void memberKeysInUrlsAreRefused() throws Exception {
        Reply reply = getJson(KEY, "/v1/members/SYN-M-757701");
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().at("/error/code").asText()).isEqualTo("IDENTIFIER_IN_URL");
        assertThat(reply.text()).doesNotContain("SYN-M-757701");
    }

    @Test
    void adminPageOpensWithTheKeyAsPasswordAndShowsNoMembers() throws Exception {
        load("members_page_1.json");
        String login = Base64.getEncoder().encodeToString(("admin:" + KEY).getBytes());
        Reply page = send(get("/admin").header("Authorization", "Basic " + login));

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.text()).contains("Ingest status", "golden members").doesNotContain("SYN-M-", "555-", "Ellsworth");
        assertThat(send(get("/v1/worklist").header("Authorization", "Basic " + login)).status()).isEqualTo(401);
    }

    @Test
    void logsNeverContainMemberData() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> captured = new ListAppender<>();
        captured.start();
        root.addAppender(captured);
        try {
            for (String file : SUPPLIED_FILES) {
                load(file);
            }
            lookup(KEY, "SYN-M-757701");
            lookup(KEY, "SYN-M-000000");
            getJson(KEY, "/v1/members/SYN-M-757701");
            getJson(KEY, "/v1/no-such-page/SYN-M-757701");
            outcome("SYN-M-757701-call", "SYN-M-757701", "reached", "2026-12-15T14:30:00Z");
            postJson(KEY, "/v1/ingest/members", members("2026-12-09", "{\"SYN-M-757701\":\"Yarbrough\"}"));
            postJson(KEY, "/v1/ingest/members", "{\"Yarbrough\": 5550101");
        } finally {
            root.detachAppender(captured);
        }

        String logs = captured.list.stream()
                .map(e -> e.getFormattedMessage() + " " + e.getMDCPropertyMap() + " "
                        + (e.getThrowableProxy() == null ? "" : e.getThrowableProxy().getMessage()))
                .collect(Collectors.joining("\n"));
        assertThat(logs).contains("ingest finished", "outcome saved");
        assertThat(logs).doesNotContain("SYN-M-").doesNotContain("Yarbrough").doesNotContain("555-01")
                .doesNotContain("5550101").doesNotContain(KEY);
    }
}
