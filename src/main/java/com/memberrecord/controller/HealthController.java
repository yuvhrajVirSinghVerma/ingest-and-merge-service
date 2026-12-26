package com.memberrecord.controller;

import com.memberrecord.logging.SafeErrorDescriber;
import com.memberrecord.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final TenantRepository tenants;

    /** The process is up. It does not touch the database, so a database outage causes no restarts. */
    @GetMapping("/healthz")
    public Map<String, String> alive() {
        return Map.of("status", "ok");
    }

    /** The service can do useful work: the database answers and tenants are set up. */
    @GetMapping("/readyz")
    public ResponseEntity<Map<String, String>> ready() {
        try {
            return tenants.count() > 0
                    ? ResponseEntity.ok(Map.of("status", "ready", "database", "ok"))
                    : ResponseEntity.status(503).body(Map.of("status", "starting", "database", "ok"));
        } catch (RuntimeException e) {
            log.warn("not ready type={}", SafeErrorDescriber.type(e));
            return ResponseEntity.status(503).body(Map.of("status", "not_ready", "database", "unavailable"));
        }
    }
}
