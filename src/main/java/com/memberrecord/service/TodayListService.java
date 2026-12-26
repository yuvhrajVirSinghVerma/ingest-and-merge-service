package com.memberrecord.service;

import com.memberrecord.config.GoldenRecordProperties;
import com.memberrecord.dto.TodayListResponse;
import com.memberrecord.dto.WorklistItem;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.WorklistEntry;
import com.memberrecord.exception.ApiException;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.WorklistEntryRepository;
import com.memberrecord.repository.WorklistEntryRepository.TodayPick;
import com.memberrecord.service.worklist.MeasureYearEnd;
import com.memberrecord.service.worklist.WorklistDateProvider;
import com.memberrecord.service.worklist.WorklistPriorityPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * "Today's 20": the best members to call today. It only reads the worklist, so the safety rules
 * have already run, and switching it off leaves nothing behind.
 */
@Service
@RequiredArgsConstructor
public class TodayListService {

    private final WorklistEntryRepository entries;
    private final GoldenMemberRepository members;
    private final WorklistPriorityPolicy policy;
    private final WorklistDateProvider date;
    private final GoldenRecordProperties properties;

    @Transactional(readOnly = true)
    public TodayListResponse find(String tenantId) {
        GoldenRecordProperties.TodayList settings = properties.todayList();
        if (!settings.enabled()) {
            throw ApiException.notFound("FEATURE_DISABLED", "Today's list is switched off. Use /v1/worklist.");
        }
        LocalDate today = date.current();
        MeasureYearEnd yearEnd = MeasureYearEnd.of(today);
        boolean closing = yearEnd.isWithin(settings.yearEndWindowDays());
        int pointsPerGap = closing ? settings.yearEndPerGap() : 0;

        List<TodayPick> picks = entries.findTodayPicks(tenantId, today.atStartOfDay(ZoneOffset.UTC).toInstant(),
                yearEnd.startsOn(), yearEnd.endsOn(), pointsPerGap, settings.size());
        String version = policy.version() + (closing ? "+year-end:" + pointsPerGap : "");
        return new TodayListResponse(today, version, yearEnd.endsOn(), yearEnd.daysLeft(), closing, picks.size(),
                items(tenantId, picks, pointsPerGap, yearEnd));
    }

    private List<WorklistItem> items(String tenantId, List<TodayPick> picks, int pointsPerGap, MeasureYearEnd yearEnd) {
        if (picks.isEmpty()) {
            return List.of();
        }
        List<String> keys = picks.stream().map(TodayPick::getMemberKey).toList();
        Map<String, WorklistEntry> entryByKey = entries.findByTenantIdAndMemberKeyIn(tenantId, keys).stream()
                .collect(Collectors.toMap(WorklistEntry::getMemberKey, Function.identity()));
        Map<String, GoldenMember> memberByKey = members.findByTenantIdAndMemberKeyIn(tenantId, keys).stream()
                .collect(Collectors.toMap(GoldenMember::getMemberKey, Function.identity()));

        List<WorklistItem> items = new ArrayList<>(picks.size());
        for (TodayPick pick : picks) {
            WorklistItem item = WorklistItem.of(items.size() + 1, entryByKey.get(pick.getMemberKey()),
                    memberByKey.get(pick.getMemberKey()));
            int extra = (int) pick.getClosingGaps() * pointsPerGap;
            if (extra > 0) {
                List<String> reasons = new ArrayList<>(item.reasons());
                reasons.add("Measure year ends in " + yearEnd.daysLeft() + " days (+" + extra + ")");
                item = item.rescored(item.score() + extra, List.copyOf(reasons));
            }
            items.add(item);
        }
        return items;
    }
}
