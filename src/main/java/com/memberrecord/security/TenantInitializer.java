package com.memberrecord.security;

import com.memberrecord.entity.Tenant;
import com.memberrecord.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Makes sure each configured tenant exists before anything is stored for it. */
@Component
@Order(1)
@RequiredArgsConstructor
public class TenantInitializer implements ApplicationRunner {

    private final TenantRepository repository;
    private final TenantRegistry registry;
    private final Clock clock;

    @Override
    public void run(ApplicationArguments args) {
        for (String tenantId : registry.tenantIds()) {
            if (!repository.existsById(tenantId)) {
                Tenant tenant = new Tenant();
                tenant.setTenantId(tenantId);
                tenant.setCreatedAt(clock.instant());
                repository.save(tenant);
            }
        }
    }
}
