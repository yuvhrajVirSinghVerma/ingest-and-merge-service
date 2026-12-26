package com.memberrecord.service;

import com.memberrecord.dto.RebuildResult;
import com.memberrecord.repository.RawEventRepository;
import com.memberrecord.repository.TenantRepository;
import com.memberrecord.service.feed.VeridianMemberFeedAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/** Recalculates a whole tenant in small transactions, so other writers are not held up for long. */
@Slf4j
@Service
@RequiredArgsConstructor
public class GoldenRecordRebuildService {

    private static final int PAGE = 500;

    private final RawEventRepository rawEvents;
    private final TenantRepository tenants;
    private final GoldenRecordService goldenRecords;
    private final TransactionTemplate transaction;

    public RebuildResult rebuildAll(String tenantId) {
        int checked = 0;
        int changed = 0;
        String after = "";
        while (true) {
            List<String> keys = rawEvents.findMemberKeysAfter(tenantId, after, PAGE);
            if (keys.isEmpty()) {
                break;
            }
            Integer pageChanged = transaction.execute(status -> {
                tenants.lockForWrite(tenantId);
                return goldenRecords.rebuild(tenantId, VeridianMemberFeedAdapter.SOURCE, keys);
            });
            checked += keys.size();
            changed += pageChanged == null ? 0 : pageChanged;
            after = keys.get(keys.size() - 1);
        }
        log.info("rebuild finished checked={} changed={}", checked, changed);
        return new RebuildResult(checked, changed);
    }
}
