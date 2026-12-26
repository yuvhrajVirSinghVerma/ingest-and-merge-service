package com.memberrecord.dto;

import java.time.LocalDate;
import java.util.List;

public record WorklistResponse(LocalDate asOf, String policy, long total, int page, int size,
                               List<WorklistItem> items) {
}
