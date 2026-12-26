package com.memberrecord.repository;

import com.memberrecord.domain.ContactOutcome;
import com.memberrecord.entity.ContactOutcomeEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContactOutcomeRepository extends JpaRepository<ContactOutcomeEvent, UUID> {

    Optional<ContactOutcomeEvent> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);

    long countByTenantId(String tenantId);

    /** The newest outcome of each member, by when the call happened. DISTINCT ON needs native SQL. */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT ON (member_key) * FROM contact_outcomes
            WHERE tenant_id = :tenantId AND member_key IN (:memberKeys)
            ORDER BY member_key, occurred_at DESC, outcome_id
            """)
    List<ContactOutcomeEvent> findLatest(@Param("tenantId") String tenantId,
                                         @Param("memberKeys") Collection<String> memberKeys);

    @Query("SELECT DISTINCT o.memberKey FROM ContactOutcomeEvent o "
            + "WHERE o.tenantId = :tenantId AND o.outcome = :outcome AND o.memberKey IN :memberKeys")
    List<String> findMemberKeysWithOutcome(@Param("tenantId") String tenantId,
                                           @Param("outcome") ContactOutcome outcome,
                                           @Param("memberKeys") Collection<String> memberKeys);
}
