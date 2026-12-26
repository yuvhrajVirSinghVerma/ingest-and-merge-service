package com.memberrecord.security;

import com.memberrecord.config.GoldenRecordProperties;
import com.memberrecord.util.ContentHasher;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Maps API keys to tenants. Only hashes are kept in memory, and bad settings stop startup. */
@Component
public class TenantRegistry {

    private static final int MIN_KEY_LENGTH = 24;
    private static final Pattern TENANT_ID = Pattern.compile("[a-z0-9][a-z0-9-]{1,62}");

    private final Map<String, String> tenantByKeyHash;

    public TenantRegistry(GoldenRecordProperties properties) {
        this.tenantByKeyHash = parse(properties.tenantKeys());
    }

    public Optional<String> tenantForKey(String apiKey) {
        return apiKey == null || apiKey.isBlank()
                ? Optional.empty()
                : Optional.ofNullable(tenantByKeyHash.get(ContentHasher.sha256(apiKey)));
    }

    public Set<String> tenantIds() {
        return new TreeSet<>(tenantByKeyHash.values());
    }

    private static Map<String, String> parse(String setting) {
        if (setting == null || setting.isBlank()) {
            throw new IllegalStateException("TENANT_KEYS is required, for example: amber-fields=<random key>");
        }
        Map<String, String> tenants = new HashMap<>();
        for (String pair : setting.split(",")) {
            int split = pair.indexOf('=');
            String tenant = split < 0 ? "" : pair.substring(0, split).strip();
            String key = split < 0 ? "" : pair.substring(split + 1).strip();
            if (!TENANT_ID.matcher(tenant).matches()) {
                throw new IllegalStateException("TENANT_KEYS has an invalid tenant ID; use a-z, 0-9 and '-'");
            }
            if (key.length() < MIN_KEY_LENGTH) {
                throw new IllegalStateException("The key for tenant " + tenant + " needs at least "
                        + MIN_KEY_LENGTH + " characters");
            }
            if (tenants.putIfAbsent(ContentHasher.sha256(key), tenant) != null) {
                throw new IllegalStateException("Two entries in TENANT_KEYS share the same key");
            }
        }
        return Map.copyOf(tenants);
    }
}
