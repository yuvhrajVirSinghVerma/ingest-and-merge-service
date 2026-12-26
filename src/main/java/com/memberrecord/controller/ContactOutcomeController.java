package com.memberrecord.controller;

import com.memberrecord.dto.ContactOutcomeRequest;
import com.memberrecord.dto.ContactOutcomeResponse;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.ContactOutcomeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ContactOutcomeController {

    private final ContactOutcomeService outcomes;

    /** 201 for a new outcome, 200 when the same request is sent again. */
    @PostMapping("/v1/outcomes")
    public ResponseEntity<ContactOutcomeResponse> record(
            @RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenantId,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ContactOutcomeRequest request) {
        ContactOutcomeResponse saved = outcomes.record(tenantId, idempotencyKey, request);
        return ResponseEntity.status(saved.replayed() ? 200 : 201).body(saved);
    }
}
