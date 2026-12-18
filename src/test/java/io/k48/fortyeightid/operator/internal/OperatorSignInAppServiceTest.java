package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.shared.exception.InvalidSignInAppException;
import io.k48.fortyeightid.shared.exception.OperatorOwnershipRequiredException;
import io.k48.fortyeightid.shared.exception.SignInAppNotFoundException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class OperatorSignInAppServiceTest {

    @Mock private OperatorSignInAppRepository repository;
    @Mock private OperatorAccountService operatorAccountService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService auditService;
    @Mock private JdbcTemplate jdbcTemplate;

    @InjectMocks private OperatorSignInAppService service;

    private final UUID accountId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    @Test
    void create_storesOnlyTheHashAndReturnsTheSecretOnce() {
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        var created = service.create(accountId, ownerId,
                new OperatorSignInAppRequest("Club app", List.of("https://club.example/callback"), null));

        assertThat(created.clientSecret()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(created.app().clientId()).startsWith("op_");
        assertThat(created.app().redirectUris()).containsExactly("https://club.example/callback");
        verify(passwordEncoder).encode(created.clientSecret());
        verify(auditService).log(eq(ownerId), eq("OPERATOR_SIGN_IN_APP_CREATED"), any());
    }

    @Test
    void create_isRefusedForACollaborator() {
        doThrow(new OperatorOwnershipRequiredException("Only the OWNER can perform this action"))
                .when(operatorAccountService).requireOwner(accountId, ownerId);

        assertThatThrownBy(() -> service.create(accountId, ownerId,
                new OperatorSignInAppRequest("Club app", List.of("https://club.example/callback"), null)))
                .isInstanceOf(OperatorOwnershipRequiredException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_isRefusedPastTheTeamLimit() {
        when(repository.countByOperatorAccountId(accountId)).thenReturn((long) OperatorSignInAppService.MAX_APPS_PER_TEAM);

        assertThatThrownBy(() -> service.create(accountId, ownerId,
                new OperatorSignInAppRequest("Club app", List.of("https://club.example/callback"), null)))
                .isInstanceOf(InvalidSignInAppException.class);
    }

    @Test
    void validUris_acceptsHttpsAndLocalhostOnly() {
        assertThat(OperatorSignInAppService.validUris(
                List.of("https://club.example/cb", "http://localhost:3000/cb", "http://127.0.0.1:8080/cb"), true))
                .hasSize(3);

        assertThatThrownBy(() -> OperatorSignInAppService.validUris(List.of("http://club.example/cb"), true))
                .isInstanceOf(InvalidSignInAppException.class);
        assertThatThrownBy(() -> OperatorSignInAppService.validUris(List.of("https://club.example/cb#x"), true))
                .isInstanceOf(InvalidSignInAppException.class);
        assertThatThrownBy(() -> OperatorSignInAppService.validUris(List.of("https://user@club.example/cb"), true))
                .isInstanceOf(InvalidSignInAppException.class);
        assertThatThrownBy(() -> OperatorSignInAppService.validUris(List.of("club.example/cb"), true))
                .isInstanceOf(InvalidSignInAppException.class);
        assertThatThrownBy(() -> OperatorSignInAppService.validUris(List.of(), true))
                .isInstanceOf(InvalidSignInAppException.class);
    }

    @Test
    void findByClientId_hidesADisabledApp() {
        var app = app();
        app.setEnabled(false);
        when(repository.findByClientId("op_abc")).thenReturn(Optional.of(app));

        assertThat(service.findByClientId("op_abc")).isEmpty();
    }

    @Test
    void findByClientId_returnsTheTeamName() {
        when(repository.findByClientId("op_abc")).thenReturn(Optional.of(app()));
        when(operatorAccountService.findAccount(accountId))
                .thenReturn(OperatorAccount.builder().id(accountId).name("Robotics Club").build());

        var found = service.findByClientId("op_abc").orElseThrow();

        assertThat(found.teamName()).isEqualTo("Robotics Club");
        assertThat(found.redirectUris()).containsExactly("https://club.example/callback");
    }

    @Test
    void findByClientId_ignoresClientsThatAreNotOperatorApps() {
        assertThat(service.findByClientId("48hub")).isEmpty();
        verify(repository, never()).findByClientId(anyString());
    }

    @Test
    void disable_dropsIssuedAuthorizations() {
        var app = app();
        when(repository.findByIdAndOperatorAccountId(app.getId(), accountId)).thenReturn(Optional.of(app));

        var view = service.setEnabled(accountId, app.getId(), ownerId, false);

        assertThat(view.enabled()).isFalse();
        verify(jdbcTemplate).update("DELETE FROM oauth2_authorization WHERE registered_client_id = ?", "op_abc");
        verify(auditService).log(eq(ownerId), eq("OPERATOR_SIGN_IN_APP_DISABLED"), any());
    }

    @Test
    void delete_isScopedToTheTeam() {
        var otherApp = UUID.randomUUID();
        when(repository.findByIdAndOperatorAccountId(otherApp, accountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(accountId, otherApp, ownerId))
                .isInstanceOf(SignInAppNotFoundException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void rotateSecret_replacesTheHash() {
        var app = app();
        when(repository.findByIdAndOperatorAccountId(app.getId(), accountId)).thenReturn(Optional.of(app));
        when(passwordEncoder.encode(anyString())).thenReturn("new-hash");

        var rotated = service.rotateSecret(accountId, app.getId(), ownerId);

        assertThat(app.getClientSecretHash()).isEqualTo("new-hash");
        assertThat(rotated.clientSecret()).isNotBlank();
        assertThat(app.getSecretRotatedAt()).isNotNull();
    }

    private OperatorSignInApp app() {
        return OperatorSignInApp.builder()
                .id(UUID.randomUUID())
                .operatorAccountId(accountId)
                .clientId("op_abc")
                .clientSecretHash("hash")
                .name("Club app")
                .redirectUris("https://club.example/callback")
                .build();
    }
}
