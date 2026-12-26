package com.memberrecord.config;

import com.memberrecord.service.merge.GoldenRecordMerger;
import com.memberrecord.service.worklist.ContactEligibilityRules;
import com.memberrecord.service.worklist.WeightedWorklistPriorityPolicy;
import com.memberrecord.service.worklist.WorklistPriorityPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wires the plain rule classes, which know nothing about Spring. */
@Configuration
public class MergeAndRankingConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    GoldenRecordMerger goldenRecordMerger() {
        return new GoldenRecordMerger();
    }

    @Bean
    ContactEligibilityRules eligibilityRules() {
        return new ContactEligibilityRules();
    }

    @Bean
    WorklistPriorityPolicy priorityPolicy(GoldenRecordProperties properties) {
        return new WeightedWorklistPriorityPolicy(properties.priority());
    }
}
