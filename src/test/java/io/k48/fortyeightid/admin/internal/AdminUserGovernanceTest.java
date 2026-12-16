package io.k48.fortyeightid.admin.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.LoginAttemptPort;
import io.k48.fortyeightid.auth.PasswordResetPort;
import io.k48.fortyeightid.auth.TokenRevocationService;
import io.k48.fortyeightid.identity.Role;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserRoleService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.identity.UserStatusService;
import io.k48.fortyeightid.identity.UserUpdateService;
import io.k48.fortyeightid.shared.exception.CannotChangeOwnRoleException;
import io.k48.fortyeightid.shared.exception.CannotDeleteOwnAccountException;
import io.k48.fortyeightid.shared.exception.CannotPromoteSuspendedUserException;
import io.k48.fortyeightid.shared.exception.InvalidRoleException;
import io.k48.fortyeightid.shared.exception.MatriculeImmutableException;
import io.k48.fortyeightid.shared.exception.UserNotFoundException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminUserGovernanceTest {

    @Mock private UserQueryService userQueryService;
    @Mock private UserRoleService userRoleService;
    @Mock private UserStatusService userStatusService;
    @Mock private UserUpdateService userUpdateService;
    @Mock private AuditService auditService;
    @Mock private TokenRevocationService tokenRevocationService;
    @Mock private PasswordResetPort passwordResetService;
    @Mock private LoginAttemptPort loginAttemptService;

    @InjectMocks
    private AdminUserService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID targetId = UUID.randomUUID();

    private User user(UserStatus status) {
        var role = new Role();
        role.setName("STUDENT");
        return User.builder().id(targetId).matricule("K48-B1-1").email("s@k48.io").name("Student")
                .passwordHash("hash").status(status).roles(new HashSet<>(Set.of(role))).build();
    }

    @Test
    void adminCannotChangeOwnRole() {
        assertThatThrownBy(() -> service.changeRole(adminId, "STUDENT", adminId))
                .isInstanceOf(CannotChangeOwnRoleException.class);
        verifyNoInteractions(userRoleService);
    }

    @Test
    void operatorRoleCannotBeAssignedByAnAdmin() {
        assertThatThrownBy(() -> service.changeRole(targetId, "OPERATOR", adminId))
                .isInstanceOf(InvalidRoleException.class);
        verifyNoInteractions(userRoleService);
    }

    @Test
    void suspendedUserCannotBePromotedToAdmin() {
        when(userQueryService.findById(targetId)).thenReturn(Optional.of(user(UserStatus.SUSPENDED)));

        assertThatThrownBy(() -> service.changeRole(targetId, "ADMIN", adminId))
                .isInstanceOf(CannotPromoteSuspendedUserException.class);
        verifyNoInteractions(userRoleService);
    }

    @Test
    void roleChangeIsAudited() {
        var active = user(UserStatus.ACTIVE);
        when(userQueryService.findById(targetId)).thenReturn(Optional.of(active));
        when(userRoleService.changeRole(targetId, "ADMIN")).thenReturn(active);

        assertThat(service.changeRole(targetId, "ADMIN", adminId)).isSameAs(active);

        verify(auditService).log(eq(adminId), eq("ROLE_CHANGED"), anyMap());
    }

    @Test
    void suspendingRevokesAllSessions() {
        var active = user(UserStatus.ACTIVE);
        when(userQueryService.findById(targetId)).thenReturn(Optional.of(active));
        when(userStatusService.changeStatus(targetId, UserStatus.SUSPENDED)).thenReturn(user(UserStatus.SUSPENDED));

        service.changeStatus(targetId, UserStatus.SUSPENDED, adminId);

        verify(tokenRevocationService).revokeAllTokensForUser(targetId);
        verify(auditService).log(eq(adminId), eq("ACCOUNT_SUSPENDED"), anyMap());
    }

    @Test
    void reactivatingDoesNotRevokeSessions() {
        when(userQueryService.findById(targetId)).thenReturn(Optional.of(user(UserStatus.SUSPENDED)));
        when(userStatusService.changeStatus(targetId, UserStatus.ACTIVE)).thenReturn(user(UserStatus.ACTIVE));

        service.changeStatus(targetId, UserStatus.ACTIVE, adminId);

        verify(tokenRevocationService, never()).revokeAllTokensForUser(any());
        verify(auditService).log(eq(adminId), eq("ACCOUNT_REACTIVATED"), anyMap());
    }

    @Test
    void statusChangeOnUnknownUserFails() {
        when(userQueryService.findById(targetId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeStatus(targetId, UserStatus.ACTIVE, adminId))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void matriculeCannotBeChanged() {
        var request = new UpdateUserRequest("K48-B2-2", null, null, null, null, null);

        assertThatThrownBy(() -> service.updateUser(targetId, request, adminId))
                .isInstanceOf(MatriculeImmutableException.class);
        verifyNoInteractions(userUpdateService);
    }

    @Test
    void profileUpdateIsAuditedOnlyWhenSomethingChanged() {
        var request = new UpdateUserRequest(null, null, "New Name", null, null, null);
        var updated = user(UserStatus.ACTIVE);
        when(userUpdateService.updateProfile(eq(targetId), any(), eq("New Name"), any(), any(), any()))
                .thenReturn(new UserUpdateService.UpdateResult(updated, List.of("name")),
                        new UserUpdateService.UpdateResult(updated, List.of()));

        service.updateUser(targetId, request, adminId);
        service.updateUser(targetId, request, adminId);

        verify(auditService).log(eq(adminId), eq("ADMIN_USER_UPDATED"), anyMap());
    }

    @Test
    void forcedResetRevokesSessionsAndSendsTheResetMail() {
        var active = user(UserStatus.ACTIVE);
        when(userQueryService.findById(targetId)).thenReturn(Optional.of(active));

        service.forcePasswordReset(targetId, adminId);

        verify(tokenRevocationService).revokeAllTokensForUser(targetId);
        verify(passwordResetService).initiatePasswordReset(active);
        verify(auditService).log(eq(adminId), eq("ADMIN_FORCE_PASSWORD_RESET"), anyMap());
    }

    @Test
    void adminCannotDeleteOwnAccount() {
        assertThatThrownBy(() -> service.softDeleteUser(adminId, adminId))
                .isInstanceOf(CannotDeleteOwnAccountException.class);
        verifyNoInteractions(userStatusService, tokenRevocationService);
    }

    @Test
    void softDeleteSuspendsAndRevokesSessions() {
        service.softDeleteUser(targetId, adminId);

        verify(userStatusService).changeStatus(targetId, UserStatus.SUSPENDED);
        verify(tokenRevocationService).revokeAllTokensForUser(targetId);
        verify(auditService).log(eq(adminId), eq("ACCOUNT_SUSPENDED"), anyMap());
        verify(loginAttemptService, never()).unlockAccount(anyString(), any());
    }
}
