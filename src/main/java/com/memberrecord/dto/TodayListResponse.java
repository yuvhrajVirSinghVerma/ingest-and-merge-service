package com.memberrecord.dto;

import java.time.LocalDate;
import java.util.List;

public record TodayListResponse(LocalDate asOf, String policy, LocalDate measureYearEndsOn, int daysLeft,
                                boolean yearEndWeightingApplied, int size, List<WorklistItem> items) {
}
