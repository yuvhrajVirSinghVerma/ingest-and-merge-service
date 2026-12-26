package com.memberrecord.repository;

import com.memberrecord.domain.CareGap;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.TenantMemberId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GoldenMemberRepository extends JpaRepository<GoldenMember, TenantMemberId> {

    Optional<GoldenMember> findByTenantIdAndMemberKey(String tenantId, String memberKey);

    List<GoldenMember> findByTenantIdAndMemberKeyIn(String tenantId, Collection<String> memberKeys);

    Page<GoldenMember> findByTenantId(String tenantId, Pageable pageable);

    Page<GoldenMember> findByTenantIdAndCareManager(String tenantId, String careManager, Pageable pageable);

    boolean existsByTenantIdAndMemberKey(String tenantId, String memberKey);

    long countByTenantId(String tenantId);

    @Query("SELECT g.measure, COUNT(m) FROM GoldenMember m JOIN m.gaps g "
            + "WHERE m.tenantId = :tenantId AND g.status = :status GROUP BY g.measure ORDER BY g.measure")
    List<Object[]> countGapsByMeasure(@Param("tenantId") String tenantId, @Param("status") CareGap.Status status);

    @Query(nativeQuery = true, value = """
            SELECT issue, count(*)
            FROM golden_members, unnest(string_to_array(issues, '|')) AS issue
            WHERE tenant_id = :tenantId GROUP BY issue ORDER BY issue
            """)
    List<Object[]> countByIssue(@Param("tenantId") String tenantId);
}
