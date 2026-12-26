package com.memberrecord.service.worklist;

import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.ChronoUnit;

/** How close a date is to the end of its measure year, which is the calendar year for every measure here. */
public record MeasureYearEnd(LocalDate startsOn, LocalDate endsOn, int daysLeft) {

    public static MeasureYearEnd of(LocalDate today) {
        LocalDate end = LocalDate.of(today.getYear(), Month.DECEMBER, 31);
        return new MeasureYearEnd(today.withDayOfYear(1), end, (int) ChronoUnit.DAYS.between(today, end));
    }

    public boolean isWithin(int days) {
        return daysLeft < days;
    }
}
