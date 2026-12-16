package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorTrafficServiceTest {

    @Mock private OperatorAccountRepository operatorAccountRepository;
    @Mock private OperatorMembershipRepository operatorMembershipRepository;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private UserQueryService userQueryService;
    @InjectMocks private OperatorTrafficService operatorTrafficService;

    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @Test
    void getTraffic_accountNotFound_throws() {
        var accountId = UUID.randomUUID();
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> operatorTrafficService.getTrafficForAccount(accountId, PAGE))
                .isInstanceOf(OperatorAccountNotFoundException.class);
    }

    @Test
    void getTraffic_withApiKey_returnsApiKeyCalls() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();
        var keyId = UUID.randomUUID();

        var account = OperatorAccount.builder()
                .id(accountId).name("Hub").ownedApiKeyId(keyId).build();
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.of(account));

        var callTime = Instant.parse("2026-12-16T10:15:00Z");
        var call = AuditLog.builder().action("API_KEY_USED")
                .createdAt(callTime).details("{\"endpoint\":\"/api/v1/users\",\"method\":\"GET\"}").build();
        when(auditLogRepository.findApiKeyUsageByKeyIdPaged(keyId.toString(), PAGE))
                .thenReturn(new PageImpl<>(List.of(call), PAGE, 1));
        when(auditLogRepository.countApiKeyCallsPerHour(keyId.toString(),
                Instant.parse("2026-12-16T10:00:00Z"), Instant.parse("2026-12-16T11:00:00Z")))
                .thenReturn(List.<Object[]>of(new Object[] {java.time.LocalDateTime.parse("2026-12-16T10:00:00"), 4L}));

        var membership = OperatorMembership.builder()
                .operatorAccountId(accountId).userId(userId)
                .memberRole(OperatorMemberRole.OWNER).status(OperatorMemberStatus.ACTIVE).build();
        when(operatorMembershipRepository.findAllByOperatorAccountId(accountId)).thenReturn(List.of(membership));
        when(auditLogRepository.findOperatorActionsByUserIdsPaged(List.of(userId), PAGE)).thenReturn(Page.empty(PAGE));
        when(userQueryService.findAllByIds(List.of(userId))).thenReturn(java.util.Map.of());

        var result = operatorTrafficService.getTrafficForAccount(accountId, PAGE);

        assertThat(result.apiKeyCalls().getTotalElements()).isEqualTo(1);
        assertThat(result.apiKeyCalls().getContent().get(0).method()).isEqualTo("GET");
        assertThat(result.apiKeyCalls().getContent().get(0).totalInWindow()).isEqualTo(4);
        assertThat(result.generatedAt()).isNotNull();
    }

    @Test
    void getTraffic_noApiKey_returnsEmptyApiKeyCalls() {
        var accountId = UUID.randomUUID();
        var userId = UUID.randomUUID();

        var account = OperatorAccount.builder()
                .id(accountId).name("Hub").ownedApiKeyId(null).build();
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.of(account));

        var membership = OperatorMembership.builder()
                .operatorAccountId(accountId).userId(userId)
                .memberRole(OperatorMemberRole.COLLABORATOR).status(OperatorMemberStatus.ACTIVE).build();
        when(operatorMembershipRepository.findAllByOperatorAccountId(accountId)).thenReturn(List.of(membership));
        when(auditLogRepository.findOperatorActionsByUserIdsPaged(List.of(userId), PAGE)).thenReturn(Page.empty(PAGE));
        when(userQueryService.findAllByIds(List.of(userId))).thenReturn(java.util.Map.of());

        var result = operatorTrafficService.getTrafficForAccount(accountId, PAGE);

        assertThat(result.apiKeyCalls()).isEmpty();
    }

    @Test
    void dashboard_countsOnlyThisAccountsMembersAndTraffic() {
        var accountId = UUID.randomUUID();
        var keyId = UUID.randomUUID();
        var owner = UUID.randomUUID();
        var invited = UUID.randomUUID();
        var account = OperatorAccount.builder().id(accountId).name("Hub").ownedApiKeyId(keyId).build();
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(operatorMembershipRepository.findAllByOperatorAccountId(accountId)).thenReturn(List.of(
                OperatorMembership.builder().operatorAccountId(accountId).userId(owner)
                        .memberRole(OperatorMemberRole.OWNER).status(OperatorMemberStatus.ACTIVE).build(),
                OperatorMembership.builder().operatorAccountId(accountId).userId(invited)
                        .memberRole(OperatorMemberRole.COLLABORATOR).status(OperatorMemberStatus.PENDING).build()));
        var one = org.springframework.data.domain.PageRequest.of(0, 1);
        when(auditLogRepository.findApiKeyUsageByKeyIdPaged(keyId.toString(), one))
                .thenReturn(new PageImpl<>(List.of(), one, 42));
        when(auditLogRepository.findOperatorActionsByUserIdsPaged(List.of(owner, invited), one))
                .thenReturn(new PageImpl<>(List.of(), one, 7));

        var result = operatorTrafficService.getDashboardForAccount(accountId);

        assertThat(result).isEqualTo(new OperatorDashboardResponse(2, 1, 1, 42, 7));
    }
}
