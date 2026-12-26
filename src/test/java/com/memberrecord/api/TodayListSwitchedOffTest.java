package com.memberrecord.api;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "golden-record.today-list.enabled=false")
class TodayListSwitchedOffTest extends ApiTestSupport {

    @Test
    void onlyTheNewListGoesAway() throws Exception {
        for (String file : SUPPLIED_FILES) {
            load(file);
        }
        Reply off = getJson(KEY, "/v1/worklist/today");
        assertThat(off.status()).isEqualTo(404);
        assertThat(off.body().at("/error/code").asText()).isEqualTo("FEATURE_DISABLED");
        assertThat(getJson(KEY, "/v1/worklist").body().get("total").asInt()).isEqualTo(82);
    }
}
