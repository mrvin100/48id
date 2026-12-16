package io.k48.fortyeightid.admin.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;

@ExtendWith(MockitoExtension.class)
class AdminAuditControllerTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private UserQueryService userQueryService;

    @InjectMocks
    private AdminAuditController adminAuditController;

    private AuditLog operatorAction(UUID userId) {
        return AuditLog.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .action("OPERATOR_ACTION")
                .details("{\"endpoint\":\"/api/v1/operator/users\",\"httpMethod\":\"GET\"}")
                .outcome(AuditOutcome.FAILURE)
                .ipAddress("192.168.1.1")
                .userAgent("Mozilla/5.0")
                .createdAt(Instant.now())
                .build();
    }

    @Test
    void adminAuditLogIsForAdminsOnly() {
        // Operators read their members' entries through /operator/audit-log.
        var rule = AdminAuditController.class.getAnnotation(PreAuthorize.class).value();
        assertThat(rule).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void getAuditLog_shouldPassEveryFilterAndExposeDetailsAndStatus() {
        var userId = UUID.randomUUID();
        var from = Instant.parse("2026-12-01T00:00:00Z");
        var to = Instant.parse("2026-12-31T00:00:00Z");
        when(auditLogRepository.search(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(operatorAction(userId))));

        ResponseEntity<Page<AuditLogResponse>> response = adminAuditController.getAuditLog(
                userId, null, "OPERATOR_ACTION", null, AuditOutcome.FAILURE, from, to, PageRequest.of(0, 20));

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue())
                .isEqualTo(new AuditLogFilter("OPERATOR_ACTION", userId, null, from, to, AuditOutcome.FAILURE));

        var entry = response.getBody().getContent().get(0);
        assertThat(entry.status()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(entry.details().get("httpMethod").asText()).isEqualTo("GET");
        assertThat(entry.details().get("endpoint").asText()).isEqualTo("/api/v1/operator/users");
    }

    @Test
    void getAuditLog_shouldResolveEveryUserOfThePageInOneQuery() {
        var userId = UUID.randomUUID();
        var user = User.builder().id(userId).matricule("K48-B1-3").name("Ada Lovelace")
                .email("ada@k48.io").passwordHash("h").build();
        when(auditLogRepository.search(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(operatorAction(userId), operatorAction(userId), operatorAction(null))));
        when(userQueryService.findAllByIds(java.util.Set.of(userId))).thenReturn(java.util.Map.of(userId, user));

        var content = adminAuditController.getAuditLog(
                null, null, null, null, null, null, null, PageRequest.of(0, 20)).getBody().getContent();

        assertThat(content.get(0).userMatricule()).isEqualTo("K48-B1-3");
        assertThat(content.get(0).userName()).isEqualTo("Ada Lovelace");
        assertThat(content.get(2).userMatricule()).isNull();
        verify(userQueryService).findAllByIds(java.util.Set.of(userId));
    }

    @Test
    void getAuditLog_shouldAcceptEventTypeAsActionAlias() {
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(Page.empty());

        adminAuditController.getAuditLog(null, null, null, "LOGIN_SUCCESS", null, null, null, PageRequest.of(0, 20));

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().action()).isEqualTo("LOGIN_SUCCESS");
    }

    @Test
    void getAuditLog_shouldResolveMatriculeToUserId() {
        var user = User.builder().id(UUID.randomUUID()).matricule("K48-B1-3").build();
        when(userQueryService.findByMatricule("K48-B1-3")).thenReturn(Optional.of(user));
        when(auditLogRepository.search(any(), any(Pageable.class))).thenReturn(Page.empty());

        adminAuditController.getAuditLog(null, "K48-B1-3", null, null, null, null, null, PageRequest.of(0, 20));

        var captor = ArgumentCaptor.forClass(AuditLogFilter.class);
        verify(auditLogRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().userId()).isEqualTo(user.getId());
    }

    @Test
    void getAuditLog_shouldReturnEmptyPage_whenMatriculeIsUnknown() {
        when(userQueryService.findByMatricule("K48-B9-9")).thenReturn(Optional.empty());

        var response = adminAuditController.getAuditLog(
                null, "K48-B9-9", null, null, null, null, null, PageRequest.of(0, 20));

        assertThat(response.getBody().getContent()).isEmpty();
        verify(auditLogRepository, never()).search(any(), any());
    }

    @Test
    void getLoginHistory_usesLoginHistoryRepositoryMethod() {
        var userId = UUID.randomUUID();
        when(auditLogRepository.findLoginHistory(eq(userId), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(operatorAction(userId))));

        adminAuditController.getLoginHistory(userId, null, null, PageRequest.of(0, 20));

        verify(auditLogRepository).findLoginHistory(eq(userId), any(), any(), any(Pageable.class));
    }
}
