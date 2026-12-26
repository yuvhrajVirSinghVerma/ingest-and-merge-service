package com.memberrecord.controller;

import com.memberrecord.dto.MemberLookupRequest;
import com.memberrecord.dto.MemberResponse;
import com.memberrecord.dto.PageResponse;
import com.memberrecord.exception.ApiException;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.MemberService;
import com.memberrecord.util.PageLimits;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService members;

    /** POST, because a member key identifies a person and URLs end up in logs and histories. */
    @PostMapping("/lookup")
    public MemberResponse lookup(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenantId,
                                 @Valid @RequestBody MemberLookupRequest request) {
        return members.findByKey(tenantId, request.memberKey().strip());
    }

    @GetMapping
    public PageResponse<MemberResponse> search(
            @RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenantId,
            @RequestParam(name = "care_manager", required = false) String careManager,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size) {
        PageLimits.check(page, size);
        return members.search(tenantId, careManager, page, size);
    }

    /** Points callers at the lookup endpoint instead of quietly accepting keys in URLs. */
    @GetMapping("/{ignored}")
    public MemberResponse keyInUrl() {
        throw ApiException.badRequest("IDENTIFIER_IN_URL",
                "Member keys are not accepted in URLs. Use POST /v1/members/lookup with a JSON body.");
    }
}
