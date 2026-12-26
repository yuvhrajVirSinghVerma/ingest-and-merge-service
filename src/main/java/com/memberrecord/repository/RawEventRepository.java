package com.memberrecord.repository;

import com.memberrecord.domain.FeedType;
import com.memberrecord.entity.RawEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RawEventRepository extends JpaRepository<RawEvent, Long> {

    /**
     * Adds a whole file in one statement and returns the member key of each row that was new.
     * Native SQL, because JPA has no "insert unless it exists". Call it inside a transaction.
     *
     * @param rows JSON array of {member_key, event_date, content_hash, payload}
     */
    @Query(nativeQuery = true, value = """
            INSERT INTO raw_events (tenant_id, source, feed, member_key, event_date, content_hash, payload,
                                    first_run_id)
            SELECT :tenantId, :source, :feed, r.member_key, r.event_date, r.content_hash, r.payload, :runId
            FROM jsonb_to_recordset(CAST(:rows AS jsonb))
                 AS r (member_key text, event_date date, content_hash text, payload jsonb)
            ON CONFLICT ON CONSTRAINT raw_events_unique DO NOTHING
            RETURNING member_key
            """)
    List<String> insertNew(@Param("tenantId") String tenantId, @Param("source") String source,
                           @Param("feed") String feed, @Param("runId") UUID runId, @Param("rows") String rows);

    List<RawEvent> findByTenantIdAndSourceAndMemberKeyIn(String tenantId, String source,
                                                         Collection<String> memberKeys);

    long countByTenantIdAndFeed(String tenantId, FeedType feed);

    /** Member keys in order, a page at a time, for rebuilds. */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT member_key FROM raw_events
            WHERE tenant_id = :tenantId AND member_key > :after
            ORDER BY member_key LIMIT :size
            """)
    List<String> findMemberKeysAfter(@Param("tenantId") String tenantId, @Param("after") String after,
                                     @Param("size") int size);
}
