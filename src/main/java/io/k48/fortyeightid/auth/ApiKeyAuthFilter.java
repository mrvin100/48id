package io.k48.fortyeightid.auth;

import io.k48.fortyeightid.audit.AuditService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class ApiKeyAuthFilter extends OncePerRequestFilter {

    /**
     * Request attribute holding the id of the 48ID user an API call was about. The identity
     * routes set it once they have found the user, and the API_KEY_USED entry records it, so
     * an operator account can list the people its application looked up.
     */
    public static final String SUBJECT_USER_ATTRIBUTE = ApiKeyAuthFilter.class.getName() + ".subjectUser";

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthFilter.class);
    private static final String API_KEY_HEADER = "X-API-Key";

    private final ApiKeyManagementPort apiKeyService;
    private final AuditService auditService;

    public ApiKeyAuthFilter(ApiKeyManagementPort apiKeyService, AuditService auditService) {
        this.apiKeyService = apiKeyService;
        this.auditService = auditService;
    }

    @Value("${fortyeightid.api.prefix:/api/v1}")
    private String apiPrefix;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var uri = request.getRequestURI();
        if ((apiPrefix + "/auth/verify-token").equals(uri)) {
            return false;
        }
        return !(uri.startsWith(apiPrefix + "/users/") && (uri.endsWith("/identity") || uri.endsWith("/exists")));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        var apiKey = request.getHeader(API_KEY_HEADER);
        if (apiKey == null || apiKey.isBlank()) {
            writeForbidden(response, "Missing X-API-Key header", "Requires X-API-Key header. Contact K48 admin to obtain an API key.");
            return;
        }

        var validKey = apiKeyService.validate(apiKey);
        if (validKey.isEmpty()) {
            log.debug("Invalid API key presented");
            writeForbidden(response, "Invalid X-API-Key header", "The supplied API key is invalid or inactive.");
            return;
        }

        var key = validKey.get();
        var authentication = new ApiKeyAuthentication(key.getId(), key.getAppName());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        apiKeyService.updateLastUsed(key);

        try {
            filterChain.doFilter(request, response);
        } finally {
            var subject = request.getAttribute(SUBJECT_USER_ATTRIBUTE);
            auditService.log(subject instanceof UUID userId ? userId : null, "API_KEY_USED", Map.of(
                    "appName", key.getAppName(),
                    "keyId", key.getId().toString(),
                    "endpoint", request.getRequestURI(),
                    "httpMethod", request.getMethod()));
        }
    }

    private void writeForbidden(HttpServletResponse response, String error, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + error + "\",\"message\":\"" + message + "\"}");
    }
}
