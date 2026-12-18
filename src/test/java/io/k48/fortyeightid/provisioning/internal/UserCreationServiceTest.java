package io.k48.fortyeightid.provisioning.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.PasswordResetPort;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserProvisioningPort;
import io.k48.fortyeightid.identity.UserRoleService;
import io.k48.fortyeightid.identity.UserStatus;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserCreationServiceTest {

    @Mock private UserProvisioningPort userProvisioning;
    @Mock private UserRoleService userRoleService;
    @Mock private PasswordResetPort passwordReset;
    @Mock private AuditService auditService;

    private UserCreationService service;
    private final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var csvImportService = new CsvImportService(userProvisioning, passwordReset, auditService);
        service = new UserCreationService(csvImportService, userProvisioning, userRoleService,
                passwordReset, auditService);
    }

    private static User user(String matricule) {
        return User.builder().id(UUID.randomUUID()).matricule(matricule)
                .email("vincent.youmssi@k48.io").name("Vincent Youmssi")
                .status(UserStatus.PENDING_ACTIVATION).build();
    }

    @Test
    void createsAStudentAndSendsTheWelcomeEmail() {
        var created = user("K48-B3-1");
        when(userProvisioning.createUser(eq("K48-B3-1"), eq("vincent.youmssi@k48.io"), eq("Vincent Youmssi"),
                eq(""), eq("B3"), eq("Software Engineering"), anyString())).thenReturn(created);

        var result = service.create(new CreateUserRequest("K48-B3-1", " vincent.youmssi@k48.io ",
                "Vincent Youmssi", null, "B3", "Software Engineering", null, null), adminId);

        assertThat(result.user()).isSameAs(created);
        assertThat(result.temporaryPassword()).isNull();
        verify(userRoleService, never()).changeRole(any(), any());
        verify(passwordReset).sendWelcomeCredentials(eq(created), anyString());
        verify(auditService).log(eq(adminId), eq("USER_CREATED"), eq(Map.of(
                "targetUser", created.getId().toString(), "matricule", "K48-B3-1", "role", "STUDENT",
                "welcomeEmail", true)));
    }

    @Test
    void givesTheAdminRoleWhenAsked() {
        var created = user("K48-B3-1");
        when(userProvisioning.createUser(any(), any(), any(), any(), any(), any(), any())).thenReturn(created);
        when(userRoleService.changeRole(created.getId(), "ADMIN")).thenReturn(created);

        service.create(new CreateUserRequest("K48-B3-1", "vincent.youmssi@k48.io", "Vincent Youmssi",
                "+237600000000", "B3", "Software Engineering", "ADMIN", null), adminId);

        verify(userRoleService).changeRole(created.getId(), "ADMIN");
    }

    @Test
    void acceptsAnyValidEmailAddress() {
        var created = user("K48-B3-1");
        when(userProvisioning.createUser(eq("K48-B3-1"), eq("vincent@gmail.com"), any(), any(), any(), any(), any()))
                .thenReturn(created);

        service.create(new CreateUserRequest("K48-B3-1", "vincent@gmail.com",
                "Vincent Youmssi", null, "B3", "Software Engineering", null, null), adminId);

        verify(passwordReset).sendWelcomeCredentials(eq(created), anyString());
    }

    @Test
    void refusesAnInvalidEmail() {
        assertThatThrownBy(() -> service.create(new CreateUserRequest("K48-B3-1", "not-an-email",
                "Vincent Youmssi", null, "B3", "Software Engineering", null, null), adminId))
                .isInstanceOf(CsvImportService.CsvImportException.class)
                .extracting("errorCode").isEqualTo("INVALID_EMAIL_FORMAT");
        verifyNoInteractions(userProvisioning, passwordReset);
    }

    @Test
    void returnsThePasswordInsteadOfSendingTheEmailWhenAsked() {
        var created = user("K48-B3-1");
        var password = org.mockito.ArgumentCaptor.forClass(String.class);
        when(userProvisioning.createUser(any(), any(), any(), any(), any(), any(), password.capture()))
                .thenReturn(created);

        var result = service.create(new CreateUserRequest("K48-B3-1", "vincent@gmail.com",
                "Vincent Youmssi", null, "B3", "Software Engineering", null, false), adminId);

        assertThat(result.temporaryPassword()).isNotBlank().isEqualTo(password.getValue());
        verifyNoInteractions(passwordReset);
        verify(auditService).log(eq(adminId), eq("USER_CREATED"), eq(Map.of(
                "targetUser", created.getId().toString(), "matricule", "K48-B3-1", "role", "STUDENT",
                "welcomeEmail", false)));
    }

    @Test
    void refusesAMatriculeThatDoesNotMatchTheBatch() {
        assertThatThrownBy(() -> service.create(new CreateUserRequest("K48-B1-1", "vincent.youmssi@k48.io",
                "Vincent Youmssi", null, "B3", "Software Engineering", null, null), adminId))
                .isInstanceOf(CsvImportService.CsvImportException.class)
                .extracting("errorCode").isEqualTo("INVALID_MATRICULE_FORMAT");
        verifyNoInteractions(userProvisioning);
    }
}
