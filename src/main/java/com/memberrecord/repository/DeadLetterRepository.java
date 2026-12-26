package com.memberrecord.repository;

import com.memberrecord.entity.DeadLetter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DeadLetterRepository extends JpaRepository<DeadLetter, Long> {

    /**
     * Saves rejected records, or counts another sighting of ones we already hold.
     *
     * @param rows JSON array of {payload_hash, reason, field, payload}
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO dead_letters (tenant_id, source, feed, context_date, payload_hash, reason, field, payload,
                                      last_run_id)
            SELECT DISTINCT ON (r.payload_hash)
                   :tenantId, :source, :feed, :contextDate, r.payload_hash, r.reason, r.field, r.payload, :runId
            FROM jsonb_to_recordset(CAST(:rows AS jsonb))
                 AS r (payload_hash text, reason text, field text, payload jsonb)
            ON CONFLICT ON CONSTRAINT dead_letters_unique DO UPDATE SET
                reason = excluded.reason, field = excluded.field, last_run_id = excluded.last_run_id,
                seen_count = dead_letters.seen_count + 1, last_seen_at = now(), resolved_at = NULL
            """)
    int upsertAll(@Param("tenantId") String tenantId, @Param("source") String source, @Param("feed") String feed,
                  @Param("contextDate") String contextDate, @Param("runId") UUID runId, @Param("rows") String rows);

    /** A record that used to fail and now parses is no longer a dead letter. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE dead_letters SET resolved_at = now()
            WHERE tenant_id = :tenantId AND source = :source AND feed = :feed AND context_date = :contextDate
              AND resolved_at IS NULL AND payload_hash IN (:hashes)
            """)
    int resolve(@Param("tenantId") String tenantId, @Param("source") String source, @Param("feed") String feed,
                @Param("contextDate") String contextDate, @Param("hashes") Collection<String> hashes);

    List<DeadLetter> findTop5000ByTenantIdAndResolvedAtIsNullOrderByDeadLetterIdAsc(String tenantId);

    @Query(nativeQuery = true, value = """
            SELECT lower(feed) || ' ' || reason || coalesce(' ' || field, ''), count(*)
            FROM dead_letters WHERE tenant_id = :tenantId AND resolved_at IS NULL GROUP BY 1 ORDER BY 1
            """)
    List<Object[]> countOpenByReason(@Param("tenantId") String tenantId);
}
