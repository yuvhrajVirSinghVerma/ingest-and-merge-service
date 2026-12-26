package com.memberrecord.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.memberrecord.domain.FeedType;
import com.memberrecord.domain.RunStatus;
import com.memberrecord.dto.IngestResult;
import com.memberrecord.dto.RebuildResult;
import com.memberrecord.security.ApiKeyAuthenticationFilter;
import com.memberrecord.service.GoldenRecordRebuildService;
import com.memberrecord.service.IngestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/ingest")
@RequiredArgsConstructor
public class IngestController {

    private final IngestService ingest;
    private final GoldenRecordRebuildService rebuild;

    @PostMapping("/members")
    public ResponseEntity<IngestResult> members(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant,
                                                @RequestBody JsonNode body) {
        return respond(ingest.ingest(tenant, FeedType.MEMBERS, body));
    }

    @PostMapping("/claims")
    public ResponseEntity<IngestResult> claims(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant,
                                               @RequestBody JsonNode body) {
        return respond(ingest.ingest(tenant, FeedType.CLAIMS, body));
    }

    @PostMapping("/dead-letters/replay")
    public List<IngestResult> replay(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant) {
        return ingest.replayDeadLetters(tenant);
    }

    /** Recalculates every golden record from the stored events, after a rule change. */
    @PostMapping("/rebuild")
    public RebuildResult rebuild(@RequestAttribute(ApiKeyAuthenticationFilter.TENANT) String tenant) {
        return rebuild.rebuildAll(tenant);
    }

    /** A file where nothing could be read fails loudly, so a scheduled job notices. */
    private static ResponseEntity<IngestResult> respond(IngestResult result) {
        int status = result.status() == RunStatus.REJECTED ? 422 : 200;
        return ResponseEntity.status(status).body(result);
    }
}
