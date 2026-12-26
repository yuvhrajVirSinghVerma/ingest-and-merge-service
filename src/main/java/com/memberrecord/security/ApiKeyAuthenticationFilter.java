package com.memberrecord.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.memberrecord.config.GoldenRecordProperties;
import com.memberrecord.dto.ApiErrorResponse;
import com.memberrecord.logging.LogFieldNames;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the tenant from the API key. The tenant is never read from the request itself, so a
 * caller cannot ask for another plan's data.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String TENANT = "golden.tenant";

    private static final String HEADER = "X-API-Key";
    private static final String BASIC = "Basic ";
    private static final String ADMIN_PAGE = "/admin";
    private static final Set<String> PUBLIC = Set.of("/healthz", "/readyz");
    /** The API description only. It contains no data. */
    private static final Set<String> DOCS = Set.of("/swagger-ui", "/v3/api-docs");

    private final TenantRegistry tenants;
    private final ObjectMapper json;
    private final long maxBodyBytes;

    public ApiKeyAuthenticationFilter(TenantRegistry tenants, ObjectMapper json, GoldenRecordProperties properties) {
        this.tenants = tenants;
        this.json = json;
        this.maxBodyBytes = properties.ingest().maxBodyBytes();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // A path such as /swagger-ui/../v1/worklist must not slip past as documentation.
        boolean plain = !path.contains("..") && !path.contains("%") && !path.contains(";");
        return PUBLIC.contains(path) || (plain && DOCS.stream().anyMatch(path::startsWith));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> tenant = tenants.tenantForKey(apiKey(request));
        if (tenant.isEmpty()) {
            if (isAdminPage(request)) {
                response.setHeader("WWW-Authenticate", "Basic realm=\"admin\", charset=\"UTF-8\"");
            }
            reject(response, 401, "UNAUTHORIZED", "A valid X-API-Key header is required.");
            return;
        }
        if (request.getContentLengthLong() > maxBodyBytes) {
            reject(response, 413, "BODY_TOO_LARGE", "Split the file into smaller pages.");
            return;
        }
        MDC.put(LogFieldNames.TENANT, tenant.get());
        request.setAttribute(TENANT, tenant.get());
        chain.doFilter(request, response);
    }

    /** Browsers cannot send a custom header, so the admin page also takes the key as a password. */
    private static String apiKey(HttpServletRequest request) {
        String key = request.getHeader(HEADER);
        String authorization = request.getHeader("Authorization");
        if (key != null || !isAdminPage(request) || authorization == null || !authorization.startsWith(BASIC)) {
            return key;
        }
        try {
            String pair = new String(Base64.getDecoder().decode(authorization.substring(BASIC.length()).strip()),
                    StandardCharsets.UTF_8);
            return pair.substring(pair.indexOf(':') + 1);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isAdminPage(HttpServletRequest request) {
        return ADMIN_PAGE.equals(request.getRequestURI());
    }

    private void reject(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getWriter(), ApiErrorResponse.of(code, message));
    }
}
