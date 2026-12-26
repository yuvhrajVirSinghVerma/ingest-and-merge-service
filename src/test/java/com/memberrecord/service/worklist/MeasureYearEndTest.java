package com.memberrecord.service.worklist;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MeasureYearEndTest {

    private static MeasureYearEnd on(String date) {
        return MeasureYearEnd.of(LocalDate.parse(date));
    }

    @Test
    void underThirtyDaysMeansTwentyNineOrFewer() {
        assertThat(on("2026-12-01").daysLeft()).isEqualTo(30);
        assertThat(on("2026-12-01").isWithin(30)).isFalse();
        assertThat(on("2026-12-02").isWithin(30)).isTrue();
        assertThat(on("2026-12-15").daysLeft()).isEqualTo(16);
        assertThat(on("2026-12-31").isWithin(30)).isTrue();
    }

    @Test
    void aNewYearStartsAgain() {
        assertThat(on("2027-01-01").isWithin(30)).isFalse();
        assertThat(on("2027-01-01").startsOn()).isEqualTo(LocalDate.parse("2027-01-01"));
    }
}
