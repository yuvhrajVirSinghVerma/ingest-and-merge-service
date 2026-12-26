package com.memberrecord.controller;

import com.memberrecord.dto.IngestStatusResponse;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.IngestStatusPage;
import com.memberrecord.service.IngestStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class IngestStatusController {

    private final IngestStatusService status;

    @GetMapping("/v1/admin/status")
    public IngestStatusResponse json(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant) {
        return status.status(tenant);
    }

    /** The same numbers for a person. The browser asks for the API key as a password. */
    @GetMapping("/admin")
    public ResponseEntity<String> page(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                .header("Cache-Control", "no-store")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'")
                .body(IngestStatusPage.render(status.status(tenant)));
    }
}
