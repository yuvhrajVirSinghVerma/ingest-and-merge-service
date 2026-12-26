package com.memberrecord.controller;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.domain.WorklistStatus;
import com.memberrecord.dto.WorklistResponse;
import com.memberrecord.exception.ApiException;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.WorklistService;
import com.memberrecord.util.PageLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WorklistController {

    private final WorklistService worklist;

    /** Ranked members to call. Other statuses list who needs a phone number or a review first. */
    @GetMapping("/v1/worklist")
    public WorklistResponse find(
            @RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenantId,
            @RequestParam(name = "status", defaultValue = "callable") String status,
            @RequestParam(name = "care_manager", required = false) String careManager,
            @RequestParam(name = "measure", required = false) String measure,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        PageLimits.check(page, size);
        return worklist.find(tenantId, status(status), careManager, measure(measure), page, size);
    }

    /** Excluded members are counted on the status page but never listed. */
    private static WorklistStatus status(String code) {
        for (WorklistStatus status : WorklistStatus.values()) {
            if (status != WorklistStatus.EXCLUDED && status.code().equals(code)) {
                return status;
            }
        }
        throw ApiException.badRequest("INVALID_STATUS", "status must be callable, needs_contact_info or needs_review.");
    }

    private static CareMeasure measure(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return CareMeasure.fromCode(code.strip())
                .orElseThrow(() -> ApiException.badRequest("INVALID_MEASURE", "measure must be COL-E, BCS-E or CBP."));
    }
}
