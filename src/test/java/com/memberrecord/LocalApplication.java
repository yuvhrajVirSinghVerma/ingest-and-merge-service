package com.memberrecord;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/**
 * Runs the service on a developer's machine with nothing to install or configure. It starts a
 * private Postgres, supplies a demo key and then starts the real application. Data is discarded
 * when it stops. It lives with the tests, so none of this is in the production build.
 */
public final class LocalApplication {

    static final int DATABASE_PORT = 5433;
    static final String DEMO_KEY = "local-demo-key-amber-fields-01";

    private LocalApplication() {
    }

    public static void main(String[] args) throws IOException {
        EmbeddedPostgres.builder().setPort(DATABASE_PORT).setPGStartupWait(Duration.ofMinutes(1)).start();
        Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost:" + DATABASE_PORT + "/postgres",
                "spring.datasource.username", "postgres",
                "spring.datasource.password", "postgres",
                "golden-record.tenant-keys", "amber-fields=" + DEMO_KEY,
                "golden-record.worklist.as-of", "2026-12-15",
                // Plain text is easier to read in an IDE than JSON.
                "logging.structured.format.console", ""
        ).forEach(System::setProperty);
        MemberGoldenRecordApplication.main(args);
    }
}
