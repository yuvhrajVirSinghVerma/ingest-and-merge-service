package com.memberrecord.service;

import com.memberrecord.dto.MemberResponse;
import com.memberrecord.dto.PageResponse;
import com.memberrecord.entity.GoldenMember;
import com.memberrecord.entity.WorklistEntry;
import com.memberrecord.exception.ApiException;
import com.memberrecord.repository.GoldenMemberRepository;
import com.memberrecord.repository.WorklistEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final GoldenMemberRepository members;
    private final WorklistEntryRepository entries;

    public MemberResponse findByKey(String tenantId, String memberKey) {
        GoldenMember member = members.findByTenantIdAndMemberKey(tenantId, memberKey)
                .orElseThrow(() -> ApiException.notFound("MEMBER_NOT_FOUND", "No such member."));
        return MemberResponse.of(member, entries.findByTenantIdAndMemberKey(tenantId, memberKey).orElseThrow());
    }

    public PageResponse<MemberResponse> search(String tenantId, String careManager, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("memberKey"));
        Page<GoldenMember> found = careManager == null || careManager.isBlank()
                ? members.findByTenantId(tenantId, pageable)
                : members.findByTenantIdAndCareManager(tenantId, careManager.strip(), pageable);

        List<String> keys = found.getContent().stream().map(GoldenMember::getMemberKey).toList();
        Map<String, WorklistEntry> byKey = keys.isEmpty() ? Map.of()
                : entries.findByTenantIdAndMemberKeyIn(tenantId, keys).stream()
                .collect(Collectors.toMap(WorklistEntry::getMemberKey, Function.identity()));
        List<MemberResponse> items = found.getContent().stream()
                .map(member -> MemberResponse.of(member, byKey.get(member.getMemberKey()))).toList();
        return new PageResponse<>(items, found.getTotalElements(), page, size);
    }
}
