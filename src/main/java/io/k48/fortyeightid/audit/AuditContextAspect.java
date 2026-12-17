package io.k48.fortyeightid.audit;

import io.k48.fortyeightid.shared.JwtAuthenticationDetails;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * AOP aspect that automatically captures audit events from annotated methods,
 * and emits OPERATOR_ACTION for the changes an operator makes to an operator account.
 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class AuditContextAspect {

    private final AuditService auditService;
    private final AuditContext auditContext;

    @Around("@annotation(auditEvent)")
    public Object captureAuditEvent(ProceedingJoinPoint joinPoint, AuditEvent auditEvent) throws Throwable {
        captureRequestContext();
        Object result = joinPoint.proceed();
        UUID userId = extractUserId(joinPoint, auditEvent.userIdExpression());
        if (userId != null) {
            auditService.log(userId, auditEvent.type(), Map.of(),
                    auditContext.getIpAddress(), auditContext.getUserAgent());
        } else {
            log.warn("Audit event '{}' skipped: could not extract user ID.", auditEvent.type());
        }
        return result;
    }

    /** HTTP methods that only read: an operator reading pages of its account is not audited. */
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    /**
     * Emits OPERATOR_ACTION when a ROLE_OPERATOR principal calls an operator route
     * ({@code /operator/...}) that changes something: POST, PUT, PATCH or DELETE.
     * Reads, and the routes an operator also uses as a student (sign-in, profile, sign-out),
     * are left out: they have their own events or change nothing, and recording them buried
     * the actions that matter.
     * A call that throws is recorded too: FAILURE for an expected refusal (a 48ID business
     * exception or a Spring Security denial), ERROR for anything else. The exception is rethrown.
     */
    @Around("within(@org.springframework.web.bind.annotation.RestController *)")
    public Object captureOperatorAction(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result;
        try {
            result = joinPoint.proceed();
        } catch (Throwable ex) {
            recordOperatorAction(isExpectedRefusal(ex) ? AuditOutcome.FAILURE : AuditOutcome.ERROR);
            throw ex;
        }
        recordOperatorAction(AuditOutcome.SUCCESS);
        return result;
    }

    private void recordOperatorAction(AuditOutcome outcome) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) return;

        boolean isOperator = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_OPERATOR".equals(a.getAuthority()));
        if (!isOperator) return;

        var requestAttributes = RequestContextHolder.getRequestAttributes();
        if (!(requestAttributes instanceof ServletRequestAttributes servletAttrs)) return;

        HttpServletRequest request = servletAttrs.getRequest();
        if (!isOperatorChange(request)) return;

        UUID userId;
        try {
            userId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ignored) {
            // principal is not a UUID — skip
            return;
        }

        String matricule = "unknown";
        if (authentication.getDetails() instanceof JwtAuthenticationDetails details) {
            matricule = details.getMatricule() != null ? details.getMatricule() : "unknown";
        }

        auditService.log(userId, "OPERATOR_ACTION", Map.of(
                "endpoint", request.getRequestURI(),
                "httpMethod", request.getMethod(),
                "userId", userId.toString(),
                "matricule", matricule,
                "timestamp", Instant.now().toString()), outcome);
    }

    private static boolean isOperatorChange(HttpServletRequest request) {
        return !READ_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT))
                && request.getRequestURI().contains("/operator/");
    }

    private static boolean isExpectedRefusal(Throwable ex) {
        return ex.getClass().getName().startsWith("io.k48.fortyeightid.")
                || ex instanceof AccessDeniedException
                || ex instanceof AuthenticationException;
    }

    private void captureRequestContext() {
        var requestAttributes = RequestContextHolder.getRequestAttributes();
        if (requestAttributes instanceof ServletRequestAttributes servletAttrs) {
            var request = servletAttrs.getRequest();
            auditContext.setIpAddress(IpUtils.extractIpAddress(request));
            auditContext.setUserAgent(request.getHeader("User-Agent"));
        }
    }

    private UUID extractUserId(ProceedingJoinPoint joinPoint, String userIdExpression) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            try {
                return UUID.fromString(authentication.getName());
            } catch (IllegalArgumentException ignored) {
                // not a UUID
            }
        }
        var signature = (MethodSignature) joinPoint.getSignature();
        var parameterNames = signature.getParameterNames();
        var args = joinPoint.getArgs();
        for (int i = 0; i < parameterNames.length; i++) {
            if (parameterNames[i].equals("userId") && args[i] instanceof UUID) {
                return (UUID) args[i];
            }
        }
        return null;
    }
}
