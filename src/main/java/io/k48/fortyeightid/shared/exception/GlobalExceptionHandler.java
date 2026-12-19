package io.k48.fortyeightid.shared.exception;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.api.OpenApiResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        log.error("Access denied", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "You do not have permission to access this resource");
        problem.setTitle("Access Denied");
        problem.setType(URI.create("https://48id.k48.io/errors/access-denied"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "ACCESS_DENIED");
        return problem;
    }

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail handleBadCredentials(BadCredentialsException ex) {
        log.error("Authentication failed", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Invalid Credentials");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-credentials"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_CREDENTIALS");
        if (ex instanceof InvalidCredentialsException invalid) {
            problem.setProperty("remainingAttempts", invalid.getAttemptsLeft());
        }
        return problem;
    }

    @ExceptionHandler(DisabledException.class)
    ProblemDetail handleDisabled(DisabledException ex) {
        log.error("Account disabled", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Account Disabled");
        problem.setType(URI.create("https://48id.k48.io/errors/account-disabled"));
        problem.setProperty("timestamp", Instant.now());
        var code = ex.getMessage().contains("suspended") ? "ACCOUNT_SUSPENDED" : "ACCOUNT_NOT_ACTIVATED";
        problem.setProperty("code", code);
        return problem;
    }

    @ExceptionHandler(AccountLockedException.class)
    ProblemDetail handleAccountLocked(AccountLockedException ex) {
        log.error("Account locked", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Account Locked");
        problem.setType(URI.create("https://48id.k48.io/errors/account-locked"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "ACCOUNT_LOCKED");
        problem.setProperty("remainingSeconds", ex.getRemainingSeconds());
        return problem;
    }

    @ExceptionHandler(UserNotFoundException.class)
    ProblemDetail handleUserNotFound(UserNotFoundException ex) {
        log.error("User not found", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("User Not Found");
        problem.setType(URI.create("https://48id.k48.io/errors/user-not-found"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "USER_NOT_FOUND");
        return problem;
    }

    @ExceptionHandler(OpenApiResourceNotFoundException.class)
    ProblemDetail handleApiDocsGroupNotFound(OpenApiResourceNotFoundException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No API document with this name");
        problem.setTitle("API Document Not Found");
        problem.setType(URI.create("https://48id.k48.io/errors/api-docs-not-found"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "API_DOCS_NOT_FOUND");
        return problem;
    }

    @ExceptionHandler(DuplicateMatriculeException.class)
    ProblemDetail handleDuplicateMatricule(DuplicateMatriculeException ex) {
        log.error("Duplicate matricule", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Matricule");
        problem.setType(URI.create("https://48id.k48.io/errors/duplicate-matricule"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "MATRICULE_ALREADY_EXISTS");
        return problem;
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail handleDuplicateEmail(DuplicateEmailException ex) {
        log.error("Duplicate email", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate Email");
        problem.setType(URI.create("https://48id.k48.io/errors/duplicate-email"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "EMAIL_ALREADY_IN_USE");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        log.error("Validation failed", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setTitle("Validation Error");
        problem.setType(URI.create("https://48id.k48.io/errors/validation"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "VALIDATION_ERROR");

        List<ViolationDetail> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ViolationDetail(fe.getField(), fe.getDefaultMessage()))
                .toList();
        problem.setProperty("violations", violations);
        return problem;
    }

    @ExceptionHandler(PasswordPolicyViolationException.class)
    ProblemDetail handlePasswordPolicyViolation(PasswordPolicyViolationException ex) {
        log.error("Password policy violation", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Password Policy Violation");
        problem.setType(URI.create("https://48id.k48.io/errors/password-policy"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "PASSWORD_POLICY_VIOLATION");
        problem.setProperty("violations", ex.getViolations());
        return problem;
    }

    @ExceptionHandler(NewPasswordSameAsCurrentException.class)
    ProblemDetail handleNewPasswordSameAsCurrent(NewPasswordSameAsCurrentException ex) {
        log.error("New password same as current", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Password Reuse Not Allowed");
        problem.setType(URI.create("https://48id.k48.io/errors/password-reuse"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "NEW_PASSWORD_SAME_AS_CURRENT");
        return problem;
    }

    @ExceptionHandler(ResetTokenInvalidException.class)
    ProblemDetail handleResetTokenInvalid(ResetTokenInvalidException ex) {
        log.error("Reset token invalid", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Reset Token Invalid");
        problem.setType(URI.create("https://48id.k48.io/errors/reset-token-invalid"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "RESET_TOKEN_INVALID");
        return problem;
    }

    @ExceptionHandler(ResetTokenExpiredException.class)
    ProblemDetail handleResetTokenExpired(ResetTokenExpiredException ex) {
        log.error("Reset token expired", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Reset Token Expired");
        problem.setType(URI.create("https://48id.k48.io/errors/reset-token-expired"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "RESET_TOKEN_EXPIRED");
        return problem;
    }

    @ExceptionHandler(JwtTokenExpiredException.class)
    ProblemDetail handleJwtExpired(JwtTokenExpiredException ex) {
        log.error("JWT token expired", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Token Expired");
        problem.setType(URI.create("https://48id.k48.io/errors/token-expired"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "TOKEN_EXPIRED");
        return problem;
    }

    @ExceptionHandler(JwtSignatureException.class)
    ProblemDetail handleJwtSignature(JwtSignatureException ex) {
        log.error("JWT signature invalid", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Token Invalid");
        problem.setType(URI.create("https://48id.k48.io/errors/token-invalid"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "TOKEN_INVALID");
        return problem;
    }

    @ExceptionHandler(RefreshTokenInvalidException.class)
    ProblemDetail handleRefreshTokenInvalid(RefreshTokenInvalidException ex) {
        log.error("Refresh token invalid", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problem.setTitle("Refresh Token Invalid");
        problem.setType(URI.create("https://48id.k48.io/errors/refresh-token-invalid"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "REFRESH_TOKEN_INVALID");
        return problem;
    }

    @ExceptionHandler(MatriculeImmutableException.class)
    ProblemDetail handleMatriculeImmutable(MatriculeImmutableException ex) {
        log.error("Matricule immutable", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Matricule Immutable");
        problem.setType(URI.create("https://48id.k48.io/errors/matricule-immutable"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "MATRICULE_IMMUTABLE");
        return problem;
    }

    @ExceptionHandler(CannotDeleteOwnAccountException.class)
    ProblemDetail handleCannotDeleteOwnAccount(CannotDeleteOwnAccountException ex) {
        log.error("Cannot delete own account", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Cannot Delete Own Account");
        problem.setType(URI.create("https://48id.k48.io/errors/cannot-delete-own-account"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "CANNOT_DELETE_OWN_ACCOUNT");
        return problem;
    }

    @ExceptionHandler(CannotChangeOwnRoleException.class)
    ProblemDetail handleCannotChangeOwnRole(CannotChangeOwnRoleException ex) {
        log.error("Cannot change own role", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Cannot Change Own Role");
        problem.setType(URI.create("https://48id.k48.io/errors/cannot-change-own-role"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "CANNOT_CHANGE_OWN_ROLE");
        return problem;
    }

    @ExceptionHandler(InvalidRoleException.class)
    ProblemDetail handleInvalidRole(InvalidRoleException ex) {
        log.warn("Invalid role change: {}", ex.getMessage());
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Role");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-role"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_ROLE");
        return problem;
    }

    @ExceptionHandler(InvalidMatriculeFormatException.class)
    ProblemDetail handleInvalidMatriculeFormat(InvalidMatriculeFormatException ex) {
        log.error("Invalid matricule format", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Matricule Format");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-matricule-format"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_MATRICULE_FORMAT");
        return problem;
    }

    @ExceptionHandler(InvalidStatusTransitionException.class)
    ProblemDetail handleInvalidStatusTransition(InvalidStatusTransitionException ex) {
        log.warn("Invalid status transition: {}", ex.getMessage());
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Invalid Status Transition");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-status-transition"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_STATUS_TRANSITION");
        return problem;
    }

    @ExceptionHandler(CannotPromoteSuspendedUserException.class)
    ProblemDetail handleCannotPromoteSuspended(CannotPromoteSuspendedUserException ex) {
        log.error("Cannot promote suspended user", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Cannot Promote Suspended User");
        problem.setType(URI.create("https://48id.k48.io/errors/cannot-promote-suspended-user"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "CANNOT_PROMOTE_SUSPENDED_USER");
        return problem;
    }


    @ExceptionHandler(OperatorAccountNotFoundException.class)
    ProblemDetail handleOperatorAccountNotFound(OperatorAccountNotFoundException ex) {
        log.error("Operator account not found", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Operator Account Not Found");
        problem.setType(URI.create("https://48id.k48.io/errors/operator-account-not-found"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "OPERATOR_ACCOUNT_NOT_FOUND");
        return problem;
    }

    @ExceptionHandler(OperatorOwnershipRequiredException.class)
    ProblemDetail handleOperatorOwnershipRequired(OperatorOwnershipRequiredException ex) {
        log.error("Operator ownership required", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setTitle("Ownership Required");
        problem.setType(URI.create("https://48id.k48.io/errors/operator-ownership-required"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "OPERATOR_OWNERSHIP_REQUIRED");
        return problem;
    }

    @ExceptionHandler(InvalidDateRangeException.class)
    ProblemDetail handleInvalidDateRange(InvalidDateRangeException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Date Range");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-date-range"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_DATE_RANGE");
        return problem;
    }

    @ExceptionHandler(InvalidSignInAppException.class)
    ProblemDetail handleInvalidSignInApp(InvalidSignInAppException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Sign-In App");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-sign-in-app"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_SIGN_IN_APP");
        return problem;
    }

    @ExceptionHandler(SignInAppNotFoundException.class)
    ProblemDetail handleSignInAppNotFound(SignInAppNotFoundException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Sign-In App Not Found");
        problem.setType(URI.create("https://48id.k48.io/errors/sign-in-app-not-found"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "SIGN_IN_APP_NOT_FOUND");
        return problem;
    }

    /** A query parameter that cannot be converted, e.g. an unknown enum value such as status=DONE. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Invalid value '%s' for parameter '%s'".formatted(ex.getValue(), ex.getName()));
        problem.setTitle("Invalid Parameter");
        problem.setType(URI.create("https://48id.k48.io/errors/invalid-parameter"));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("code", "INVALID_PARAMETER");
        return problem;
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail handleIllegalState(IllegalStateException ex) {
        log.error("Illegal state", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Conflict");
        problem.setType(URI.create("https://48id.k48.io/errors/conflict"));
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(RuntimeException.class)
    ProblemDetail handleUnexpected(RuntimeException ex) {
        log.error("Unexpected error", ex);
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
        problem.setTitle("Internal Server Error");
        problem.setType(URI.create("https://48id.k48.io/errors/internal"));
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    record ViolationDetail(String field, String message) {}
}
