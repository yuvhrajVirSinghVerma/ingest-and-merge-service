package com.memberrecord.service.worklist;

import com.memberrecord.config.GoldenRecordProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** The date priorities are worked out for: a fixed one from settings, or today. */
@Component
public class WorklistDateProvider {

    private final LocalDate fixed;
    private final Clock clock;

    public WorklistDateProvider(GoldenRecordProperties properties, Clock clock) {
        String asOf = properties.worklist().asOf();
        this.fixed = asOf == null || asOf.isBlank() ? null : LocalDate.parse(asOf.strip());
        this.clock = clock;
    }

    public LocalDate current() {
        return fixed != null ? fixed : LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }
}
