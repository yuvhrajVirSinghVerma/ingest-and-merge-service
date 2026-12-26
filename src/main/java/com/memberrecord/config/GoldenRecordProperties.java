package com.memberrecord.config;

import com.memberrecord.service.worklist.WeightedWorklistPriorityPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("golden-record")
public record GoldenRecordProperties(
        String tenantKeys,
        Ingest ingest,
        Worklist worklist,
        WeightedWorklistPriorityPolicy.Weights priority,
        TodayList todayList) {

    public record Ingest(int maxRecords, long maxBodyBytes) {
    }

    public record Worklist(String asOf, long refreshMs) {
    }

    public record TodayList(boolean enabled, int size, int yearEndWindowDays, int yearEndPerGap) {
    }
}
