package com.memberrecord.repository;

import com.memberrecord.entity.Tenant;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TenantRepository extends JpaRepository<Tenant, String> {

    /**
     * Locks the tenant row until the transaction ends, so one writer at a time changes a
     * tenant's golden data. Without it, a member load and a claim load running together could
     * each miss the other's uncommitted events.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tenant t WHERE t.tenantId = :tenantId")
    Optional<Tenant> lockForWrite(@Param("tenantId") String tenantId);
}
