package com.memberrecord.api;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;

/** Starts the whole application against a real Postgres, which the test starts itself. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class PostgresIntegrationTest {

    static final String KEY = "test-key-amber-fields-000001";
    static final String OTHER_KEY = "test-key-other-plan-00000002";

    private static final EmbeddedPostgres POSTGRES = start();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:" + POSTGRES.getPort() + "/postgres");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("golden-record.tenant-keys", () -> "amber-fields=" + KEY + ",other-plan=" + OTHER_KEY);
        registry.add("golden-record.worklist.as-of", () -> "2026-12-15");
    }

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.builder().setPGStartupWait(Duration.ofMinutes(1)).start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
