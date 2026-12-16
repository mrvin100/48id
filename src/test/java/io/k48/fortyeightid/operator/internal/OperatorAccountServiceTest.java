package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.ApiKey;
import io.k48.fortyeightid.auth.ApiKeyManagementPort;
import io.k48.fortyeightid.auth.ApiKeyManagementPort.ApiKeyCreationResult;
import io.k48.fortyeightid.auth.EmailPort;
import io.k48.fortyeightid.auth.OperatorInviteTokenPort;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserRoleService;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import io.k48.fortyeightid.shared.exception.OperatorOwnershipRequiredException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class OperatorAccountServiceTest {

    @Mock private OperatorAccountRepository operatorAccountRepository;
    @Mock private OperatorMembershipRepository operatorMembershipRepository;
    @Mock private OperatorInviteTokenPort operatorInviteTokenPort;
    @Mock private ApiKeyManagementPort apiKeyManagementPort;
    @Mock private UserQueryService userQueryService;
    @Mock private UserRoleService userRoleService;
    @Mock private AuditService auditService;
    @Mock private EmailPort emailPort;

    @InjectMocks private OperatorAccountService service;

    // ── Account creation ──────────────────────────────────────────────────────

    @Test
    void createAccount_savesAndReturnsAccount() {
        var studentId = UUID.randomUUID();
        var saved = buildAccount(UUID.randomUUID(), "K48 Ops");
        when(operatorAccountRepository.save(any())).thenReturn(saved);

        var result = service.createAccountForStudent("K48 Ops", null, studentId);

        assertThat(result.getName()).isEqualTo("K48 Ops");
        assertThat(result.getId()).isEqualTo(saved.getId());
        verify(auditService).log(eq(studentId), eq("OPERATOR_ACCOUNT_CREATED"), any());
    }

    // ── Invite — email sent after commit ──────────────────────────────────────

    @Test
    void inviteMemberByMatricule_savesMembershipAndSendsEmail() {
        var ownerId = UUID.randomUUID();
        var accountId = UUID.randomUUID();
        var inviteeId = UUID.randomUUID();
        var invitee = buildUser(inviteeId);
        var ownerMembership = buildMembership(accountId, ownerId, OperatorMemberRole.OWNER, OperatorMemberStatus.ACTIVE);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, ownerId))
                .thenReturn(Optional.of(ownerMembership));
        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, inviteeId))
                .thenReturn(Optional.empty());
        when(userQueryService.findByMatricule("K48-001")).thenReturn(Optional.of(invitee));
        when(operatorInviteTokenPort.createInviteToken(eq(inviteeId), eq(accountId), anyLong())).thenReturn("raw-token");

        service.inviteMemberByMatricule(accountId, "K48-001", ownerId);

        verify(operatorMembershipRepository).save(any(OperatorMembership.class));
        verify(emailPort).sendOperatorInviteEmail(eq(invitee.getEmail()), eq(invitee.getName()), eq("raw-token"));
        verify(auditService).log(eq(ownerId), eq("OPERATOR_MEMBER_INVITED"), any());
    }

    // ── Accept invite — exact lookup by accountId ─────────────────────────────

    @Test
    void acceptInvite_transitionsPendingToActive() {
        var userId = UUID.randomUUID();
        var accountId = UUID.randomUUID();
        var membership = buildMembership(accountId, userId, OperatorMemberRole.OWNER, OperatorMemberStatus.PENDING);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserIdAndStatus(accountId, userId, OperatorMemberStatus.PENDING))
                .thenReturn(Optional.of(membership));

        service.acceptInvite(userId, accountId);

        assertThat(membership.getStatus()).isEqualTo(OperatorMemberStatus.ACTIVE);
        verify(operatorMembershipRepository).save(membership);
    }

    @Test
    void acceptInvite_throwsWhenNoPendingInvite() {
        var userId = UUID.randomUUID();
        var accountId = UUID.randomUUID();
        when(operatorMembershipRepository.findByOperatorAccountIdAndUserIdAndStatus(accountId, userId, OperatorMemberStatus.PENDING))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.acceptInvite(userId, accountId))
                .isInstanceOf(OperatorAccountNotFoundException.class);
    }

    // ── PENDING member cannot access API key operations ───────────────────────

    @Test
    void createApiKey_pendingMemberCannotCreate() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var membership = buildMembership(accountId, userId, OperatorMemberRole.OWNER, OperatorMemberStatus.PENDING);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(() -> service.createApiKey(accountId, userId, "MyApp", "desc"))
                .isInstanceOf(OperatorOwnershipRequiredException.class)
                .hasMessageContaining("not active");
    }

    // ── API key — OWNER (ACTIVE) can create ───────────────────────────────────

    @Test
    void createApiKey_activeOwnerCanCreate() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var account = buildAccount(accountId, "K48 Ops");
        var membership = buildMembership(accountId, userId, OperatorMemberRole.OWNER, OperatorMemberStatus.ACTIVE);
        var apiKey = buildApiKey(UUID.randomUUID());
        var creationResult = new ApiKeyCreationResult("raw-key", apiKey);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(membership));
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(apiKeyManagementPort.createApiKey(anyString(), anyString(), eq(userId))).thenReturn(creationResult);
        when(operatorAccountRepository.save(any())).thenReturn(account);

        var result = service.createApiKey(accountId, userId, "MyApp", "desc");

        assertThat(result.rawKey()).isEqualTo("raw-key");
        assertThat(account.getOwnedApiKeyId()).isEqualTo(apiKey.getId());
    }

    // ── COLLABORATOR cannot modify ────────────────────────────────────────────

    @Test
    void createApiKey_collaboratorCannotCreate() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var membership = buildMembership(accountId, userId, OperatorMemberRole.COLLABORATOR, OperatorMemberStatus.ACTIVE);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(() -> service.createApiKey(accountId, userId, "MyApp", "desc"))
                .isInstanceOf(OperatorOwnershipRequiredException.class)
                .hasMessageContaining("OWNER");
    }

    @Test
    void rotateApiKey_collaboratorCannotRotate() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var membership = buildMembership(accountId, userId, OperatorMemberRole.COLLABORATOR, OperatorMemberStatus.ACTIVE);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(() -> service.rotateApiKey(accountId, userId))
                .isInstanceOf(OperatorOwnershipRequiredException.class);
    }

    @Test
    void deleteApiKey_collaboratorCannotDelete() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var membership = buildMembership(accountId, userId, OperatorMemberRole.COLLABORATOR, OperatorMemberStatus.ACTIVE);

        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, userId))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(() -> service.deleteApiKey(accountId, userId))
                .isInstanceOf(OperatorOwnershipRequiredException.class);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private OperatorAccount buildAccount(UUID id, String name) {
        return OperatorAccount.builder().id(id).name(name).createdAt(Instant.now()).build();
    }

    private OperatorMembership buildMembership(UUID accountId, UUID userId, OperatorMemberRole role, OperatorMemberStatus status) {
        return OperatorMembership.builder()
                .id(UUID.randomUUID())
                .operatorAccountId(accountId)
                .userId(userId)
                .memberRole(role)
                .status(status)
                .createdAt(Instant.now())
                .build();
    }

    private User buildUser(UUID id) {
        return User.builder().id(id).email("operator@k48.io").name("Operator User")
                .matricule("K48-B1-1").passwordHash("hash").build();
    }

    @Test
    void listAccountsForUser_shouldReturnAPageOfActiveMemberships() {
        var userId = UUID.randomUUID();
        var accountId = UUID.randomUUID();
        var pageable = PageRequest.of(0, 20);
        var membership = OperatorMembership.builder().operatorAccountId(accountId).userId(userId)
                .memberRole(OperatorMemberRole.COLLABORATOR).status(OperatorMemberStatus.ACTIVE).build();
        when(operatorMembershipRepository.findAllByUserIdAndStatus(userId, OperatorMemberStatus.ACTIVE, pageable))
                .thenReturn(new PageImpl<>(List.of(membership), pageable, 1));
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.of(
                OperatorAccount.builder().id(accountId).name("Hub").createdAt(Instant.now()).build()));

        var page = service.listAccountsForUser(userId, pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).name()).isEqualTo("Hub");
        assertThat(page.getContent().get(0).memberRole()).isEqualTo("COLLABORATOR");
    }

    @Test
    void listMembersWithUsers_shouldRefuseANonMember() {
        var accountId = UUID.randomUUID();
        var outsider = UUID.randomUUID();
        when(operatorMembershipRepository.findByOperatorAccountIdAndUserId(accountId, outsider))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listMembersWithUsers(accountId, outsider, PageRequest.of(0, 20)))
                .isInstanceOf(OperatorOwnershipRequiredException.class);
    }

    private ApiKey buildApiKey(UUID id) {
        return ApiKey.builder().id(id).appName("MyApp").keyHash("hash").createdAt(Instant.now()).build();
    }
}
