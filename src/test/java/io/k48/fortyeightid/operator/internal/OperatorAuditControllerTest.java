package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditLog;
import io.k48.fortyeightid.audit.AuditLogFilter;
import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.audit.AuditOutcome;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class OperatorAuditControllerTest {

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private UserQueryService userQueryService;
    @Mock
    private OperatorAccountService operatorAccountService;

    @InjectMocks
    private OperatorAuditController operatorAuditController;

    private final UUID accountId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final String callerId = memberId.toString();

    @BeforeEach
    void setUp() {
        var active = OperatorMembership.builder().userId(memberId).status(OperatorMemberStatus.ACTIVE).build();
        var pending = OperatorMembership.builder().userId(UUID.randomUUID()).status(OperatorMemberStatus.PENDING).build();
        when(operatorAccountService.listMembers(accountId)).thenReturn(List.of(active, pending));
    }

    @Test
    void getAuditLog_shouldScopeToActiveMembers_whenNoUserFilter() {
        var entry = AuditLog.builder().id(UUID.randomUUID()).userId(memberId).action("LOGIN_SUCCESS")
                .createdAt(Instant.now()).build();
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(entry)));

        var response = operatorAuditController.getAuditLog(
                accountId, null, null, null, null, null, null, null, PageRequest.of(0, 20), callerId);

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().scopeUserIds()).containsExactly(memberId);
        assertThat(response.getBody().getContent()).hasSize(1);
        assertThat(response.getBody().getContent().get(0).status()).isEqualTo(AuditOutcome.SUCCESS);
    }

    @Test
    void getAuditLog_shouldIncludeTheMembersMatriculeAndName() {
        var entry = AuditLog.builder().id(UUID.randomUUID()).userId(memberId).action("OPERATOR_ACTION")
                .createdAt(Instant.now()).build();
        var member = User.builder().id(memberId).matricule("K48-B2-7").name("Grace Hopper")
                .email("grace@k48.io").passwordHash("h").build();
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(entry)));
        when(userQueryService.findAllByIds(java.util.Set.of(memberId))).thenReturn(java.util.Map.of(memberId, member));

        var row = operatorAuditController.getAuditLog(
                accountId, null, null, null, null, null, null, null, PageRequest.of(0, 20), callerId)
                .getBody().getContent().get(0);

        assertThat(row.userMatricule()).isEqualTo("K48-B2-7");
        assertThat(row.userName()).isEqualTo("Grace Hopper");
    }

    @Test
    void getAuditLog_shouldPassActionStatusAndPeriod() {
        var from = Instant.parse("2026-12-01T00:00:00Z");
        var to = Instant.parse("2026-12-02T00:00:00Z");
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        operatorAuditController.getAuditLog(accountId, memberId, null, "OPERATOR_ACTION", null,
                AuditOutcome.ERROR, from, to, PageRequest.of(0, 20), callerId);

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue()).isEqualTo(
                new AuditLogFilter("OPERATOR_ACTION", memberId, List.of(memberId), from, to, AuditOutcome.ERROR));
    }

    @Test
    void getAuditLog_shouldReturnEmptyPage_whenUserIsNotAMember() {
        var response = operatorAuditController.getAuditLog(
                accountId, UUID.randomUUID(), null, null, null, null, null, null, PageRequest.of(0, 20), callerId);

        assertThat(response.getBody().getContent()).isEmpty();
        verify(auditLogRepository, never()).search(any(), any());
    }

    @Test
    void getAuditLog_shouldFilterByMatriculeWithinTheAccount() {
        var member = User.builder().id(memberId).matricule("K48-B1-3").build();
        when(userQueryService.findByMatricule("K48-B1-3")).thenReturn(Optional.of(member));
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        operatorAuditController.getAuditLog(
                accountId, null, "K48-B1-3", null, null, null, null, null, PageRequest.of(0, 20), callerId);

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().userId()).isEqualTo(memberId);
    }
}
