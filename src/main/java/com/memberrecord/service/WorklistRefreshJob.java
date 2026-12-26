package com.memberrecord.service;

import com.memberrecord.logging.SafeErrorDescriber;
import com.memberrecord.security.TenantRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rescores the worklist at startup and every hour, so a new day or new weights take effect. */
@Component
@Order(2)
public class WorklistRefreshJob implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorklistRefreshJob.class);

    private static final int PAGE = 500;

    private final WorklistService worklist;
    private final TenantRegistry tenants;

    public WorklistRefreshJob(WorklistService worklist, TenantRegistry tenants) {
        this.worklist = worklist;
        this.tenants = tenants;
    }

    @Override
    public void run(ApplicationArguments args) {
        refreshAll();
    }

    @Scheduled(initialDelayString = "${golden-record.worklist.refresh-ms}", fixedDelayString = "${golden-record.worklist.refresh-ms}")
    public void refreshHourly() {
        refreshAll();
    }

    /** One tenant's failure must not stop the others. */
    private void refreshAll() {
        for (String tenant : tenants.tenantIds()) {
            try {
                int updated = 0;
                int page;
                do {
                    page = worklist.refreshStale(tenant, PAGE);
                    updated += page;
                } while (page == PAGE);
                if (updated > 0) {
                    log.info("worklist rescored tenant={} members={}", tenant, updated);
                }
            } catch (RuntimeException e) {
                log.error("worklist refresh failed tenant={} type={}", tenant, SafeErrorDescriber.type(e));
            }
        }
    }
}
