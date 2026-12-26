package com.memberrecord.repository;

import com.memberrecord.entity.TenantMemberId;
import com.memberrecord.entity.WorklistEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorklistEntryRepository extends JpaRepository<WorklistEntry, TenantMemberId> {

    /** Optional filters: a blank value means "any". */
    String FILTER = """
             FROM worklist_entries w
             WHERE w.tenant_id = :tenantId AND w.status = :status
               AND (:careManager = '' OR w.care_manager = :careManager)
               AND (:measure = '' OR EXISTS (
                    SELECT 1 FROM member_gaps g
                    WHERE g.tenant_id = w.tenant_id AND g.member_key = w.member_key
                      AND g.measure = :measure AND g.status = 'OPEN'))
            """;

    Optional<WorklistEntry> findByTenantIdAndMemberKey(String tenantId, String memberKey);

    List<WorklistEntry> findByTenantIdAndMemberKeyIn(String tenantId, Collection<String> memberKeys);

    /** Highest score first, then whoever has waited longest. Matches the worklist_rank index. */
    @Query(nativeQuery = true, value = "SELECT w.*" + FILTER
            + " ORDER BY w.score DESC, w.last_contact_at ASC NULLS FIRST, w.member_key"
            + " LIMIT :size OFFSET :offset")
    List<WorklistEntry> findRanked(@Param("tenantId") String tenantId, @Param("status") String status,
                                   @Param("careManager") String careManager, @Param("measure") String measure,
                                   @Param("size") int size, @Param("offset") long offset);

    @Query(nativeQuery = true, value = "SELECT count(*)" + FILTER)
    long countRanked(@Param("tenantId") String tenantId, @Param("status") String status,
                     @Param("careManager") String careManager, @Param("measure") String measure);

    /** Members scored for another date or by another policy version. */
    @Query(nativeQuery = true, value = """
            SELECT member_key FROM worklist_entries
            WHERE tenant_id = :tenantId AND (as_of <> :asOf OR policy_version <> :policyVersion)
            ORDER BY member_key LIMIT :size
            """)
    List<String> findStaleMemberKeys(@Param("tenantId") String tenantId, @Param("asOf") LocalDate asOf,
                                     @Param("policyVersion") String policyVersion, @Param("size") int size);

    @Query("SELECT w.status, COUNT(w) FROM WorklistEntry w WHERE w.tenantId = :tenantId "
            + "GROUP BY w.status ORDER BY w.status")
    List<Object[]> countByStatus(@Param("tenantId") String tenantId);
}
