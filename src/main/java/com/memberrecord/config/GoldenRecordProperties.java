package com.memberrecord.config;

import com.memberrecord.service.worklist.WeightedWorklistPriorityPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("golden-record")
public record GoldenRecordProperties(
        String tenantKeys,
        Ingest ingest,
        Worklist worklist,
        WeightedWorklistPriorityPolicy.Weights priority) {

    public record Ingest(int maxRecords, long maxBodyBytes) {
    }

    public record Worklist(String asOf, long refreshMs) {
    }
}
