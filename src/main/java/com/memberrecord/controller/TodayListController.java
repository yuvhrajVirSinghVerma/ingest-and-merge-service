package com.memberrecord.controller;

import com.memberrecord.dto.TodayListResponse;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.TodayListService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TodayListController {

    private final TodayListService todayList;

    /** Up to 20 members to call today. Set TODAY_LIST_ENABLED=false to switch it off. */
    @GetMapping("/v1/worklist/today")
    public TodayListResponse find(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenantId) {
        return todayList.find(tenantId);
    }
}
