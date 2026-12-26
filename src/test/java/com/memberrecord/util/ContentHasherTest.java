package com.memberrecord.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContentHasherTest {

    private static String hash(String json) throws Exception {
        return ContentHasher.ofJson(new ObjectMapper().readTree(json));
    }

    @Test
    void fieldOrderAndSpacingDoNotMatterButContentDoes() throws Exception {
        assertThat(hash("{\"a\":1,\"b\":{\"c\":2,\"d\":[1,2]}}"))
                .isEqualTo(hash("{ \"b\": {\"d\":[1,2], \"c\":2}, \"a\": 1 }"));
        assertThat(hash("{\"a\":1}")).isNotEqualTo(hash("{\"a\":\"1\"}"));
        assertThat(hash("{\"a\":[1,2]}")).isNotEqualTo(hash("{\"a\":[2,1]}"));
        assertThat(hash("{\"a\":null}")).isNotEqualTo(hash("{}"));
    }
}
