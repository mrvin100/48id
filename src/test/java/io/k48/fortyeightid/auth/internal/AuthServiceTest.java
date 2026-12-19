package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditOutcome;
import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.PasswordPolicyService;
import io.k48.fortyeightid.identity.Role;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.identity.internal.UserRepository;
import io.k48.fortyeightid.shared.exception.PasswordPolicyViolationException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private JwtConfig jwtConfig;

    @Mock
    private AuditService auditService;

    @Mock
    private PasswordPolicyService passwordPolicyService;

    @Mock
    private LoginAttemptService loginAttemptService;

    @InjectMocks
    private AuthService authService;

    @Test
    void changePassword_successfullyChangesPassword() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(userQueryService.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass@456")).thenReturn("newHash");

        var request = new ChangePasswordRequest("OldPass@123", "NewPass@456");
        authService.changePassword(userId, request);

        assertThat(user.getPasswordHash()).isEqualTo("newHash");
        assertThat(user.isRequiresPasswordChange()).isFalse();
        verify(refreshTokenService, times(1)).revokeAllForUser(userId);
        verify(auditService, times(1)).log(eq(userId), eq("PASSWORD_CHANGED"), any());
    }

    @Test
    void changePassword_throwsWhenCurrentPasswordIsWrong() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPass@123", "oldHash")).thenReturn(false);

        var request = new ChangePasswordRequest("WrongPass@123", "NewPass@456");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Current password is incorrect.");
    }

    @Test
    void changePassword_throwsWhenNewPasswordTooShort() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("OldPass@123", "Short1!");
        doThrow(new PasswordPolicyViolationException(List.of("Password must be at least 8 characters long")))
                .when(passwordPolicyService).validate("Short1!");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(PasswordPolicyViolationException.class);
    }

    @Test
    void changePassword_throwsWhenNewPasswordMissingUppercase() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("OldPass@123", "lowercase1@");
        doThrow(new PasswordPolicyViolationException(List.of("Password must contain at least one uppercase letter (A-Z)")))
                .when(passwordPolicyService).validate("lowercase1@");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(PasswordPolicyViolationException.class);
    }

    @Test
    void changePassword_throwsWhenNewPasswordMissingLowercase() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("OldPass@123", "UPPERCASE1@");
        doThrow(new PasswordPolicyViolationException(List.of("Password must contain at least one lowercase letter (a-z)")))
                .when(passwordPolicyService).validate("UPPERCASE1@");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(PasswordPolicyViolationException.class);
    }

    @Test
    void changePassword_throwsWhenNewPasswordMissingDigit() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("OldPass@123", "NoDigit@Abc");
        doThrow(new PasswordPolicyViolationException(List.of("Password must contain at least one digit (0-9)")))
                .when(passwordPolicyService).validate("NoDigit@Abc");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(PasswordPolicyViolationException.class);
    }

    @Test
    void changePassword_throwsWhenNewPasswordMissingSpecialChar() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("OldPass@123", "NoSpecial1A");
        doThrow(new PasswordPolicyViolationException(List.of("Password must contain at least one special character (@$!%*?&)")))
                .when(passwordPolicyService).validate("NoSpecial1A");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(PasswordPolicyViolationException.class);
    }

    @Test
    void changePassword_throwsWhenUserNotFound() {
        var userId = UUID.randomUUID();
        when(userQueryService.findById(userId)).thenReturn(Optional.empty());

        var request = new ChangePasswordRequest("OldPass@123", "NewPass@456");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(io.k48.fortyeightid.shared.exception.UserNotFoundException.class);
    }

    @Test
    void changePassword_throwsWhenNewPasswordIsSameAsCurrent() {
        var userId = UUID.randomUUID();
        var user = createUser(userId, "oldHash");

        when(userQueryService.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("SamePass@123", "oldHash")).thenReturn(true);
        when(passwordEncoder.matches("SamePass@123", "oldHash")).thenReturn(true);

        var request = new ChangePasswordRequest("SamePass@123", "SamePass@123");

        assertThatThrownBy(() -> authService.changePassword(userId, request))
                .isInstanceOf(io.k48.fortyeightid.shared.exception.NewPasswordSameAsCurrentException.class);
    }

    @Test
    void login_shouldActivateAccount_whenPendingUserLogsInWithCorrectPassword() {
        var user = createUser(UUID.randomUUID(), "hashed");
        user.setStatus(UserStatus.PENDING_ACTIVATION);
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("TempPass@123", "hashed")).thenReturn(true);

        var response = authService.login(new LoginRequest("K48-B1-1", "TempPass@123"));

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(response.user().status()).isEqualTo("ACTIVE");
        verify(auditService).log(eq(user.getId()), eq("ACCOUNT_ACTIVATED"), any());
        verify(auditService).log(eq(user.getId()), eq("LOGIN_SUCCESS"), any());
    }

    @Test
    void login_shouldKeepAccountPending_whenPasswordIsWrong() {
        var user = createUser(UUID.randomUUID(), "hashed");
        user.setStatus(UserStatus.PENDING_ACTIVATION);
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("K48-B1-1", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        verify(auditService, never()).log(any(), eq("ACCOUNT_ACTIVATED"), any());
        verify(auditService).log(eq(user.getId()), eq("LOGIN_FAILED"), any(), eq(AuditOutcome.FAILURE));
    }

    @Test
    void login_shouldNotLogActivation_whenAccountIsAlreadyActive() {
        var user = createUser(UUID.randomUUID(), "hashed");
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Secure@123", "hashed")).thenReturn(true);

        authService.login(new LoginRequest("K48-B1-1", "Secure@123"));

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(auditService, never()).log(any(), eq("ACCOUNT_ACTIVATED"), any());
    }

    private User createUser(UUID id, String passwordHash) {
        var role = new Role();
        role.setName("STUDENT");

        return User.builder()
                .id(id)
                .matricule("K48-B1-1")
                .email("test@k48.io")
                .name("Test User")
                .passwordHash(passwordHash)
                .status(UserStatus.ACTIVE)
                .batch("2024")
                .specialization("SE")
                .phone("+237600000000")
                .profileCompleted(false)
                .requiresPasswordChange(true)
                .roles(Set.of(role))
                .build();
    }

    @Test
    void login_saysHowManyTriesRemain_whenPasswordIsWrong() {
        var user = createUser(UUID.randomUUID(), "hashed");
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);
        when(loginAttemptService.recordFailedAttempt("K48-B1-1")).thenReturn(false);
        when(loginAttemptService.remainingAttempts("K48-B1-1")).thenReturn(3);

        assertThatThrownBy(() -> authService.login(new LoginRequest("K48-B1-1", "wrong")))
                .isInstanceOfSatisfying(io.k48.fortyeightid.shared.exception.InvalidCredentialsException.class,
                        e -> assertThat(e.getAttemptsLeft()).isEqualTo(3));
    }

    @Test
    void login_reportsTheLockAndItsLength_whenThisAttemptLocksTheAccount() {
        var user = createUser(UUID.randomUUID(), "hashed");
        when(userQueryService.findByMatricule("K48-B1-1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);
        when(loginAttemptService.recordFailedAttempt("K48-B1-1")).thenReturn(true);
        when(loginAttemptService.getRemainingLockoutTime("K48-B1-1")).thenReturn(900L);

        assertThatThrownBy(() -> authService.login(new LoginRequest("K48-B1-1", "wrong")))
                .isInstanceOfSatisfying(io.k48.fortyeightid.shared.exception.AccountLockedException.class,
                        e -> assertThat(e.getRemainingSeconds()).isEqualTo(900L))
                .hasMessageContaining("Try again in 15 minutes.");
    }
}
