package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditLogRepository;
import io.k48.fortyeightid.identity.User;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.identity.UserStatus;
import io.k48.fortyeightid.shared.exception.OperatorAccountNotFoundException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class OperatorApiConsumerServiceTest {

    @Mock private OperatorAccountRepository operatorAccountRepository;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private UserQueryService userQueryService;

    @InjectMocks
    private OperatorApiConsumerService service;

    @Test
    void unknownAccountFails() {
        var accountId = UUID.randomUUID();
        when(operatorAccountRepository.findById(accountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listApiConsumers(accountId, PageRequest.of(0, 20)))
                .isInstanceOf(OperatorAccountNotFoundException.class);
    }

    @Test
    void accountWithoutApiKeyHasNoConsumers() {
        var account = OperatorAccount.builder().id(UUID.randomUUID()).name("Hub").build();
        when(operatorAccountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        assertThat(service.listApiConsumers(account.getId(), PageRequest.of(0, 20))).isEmpty();
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void consumersComeFromTheDatabaseAggregateEnrichedWithProfiles() {
        var keyId = UUID.randomUUID();
        var account = OperatorAccount.builder().id(UUID.randomUUID()).name("Hub").ownedApiKeyId(keyId).build();
        var userId = UUID.randomUUID();
        var first = OffsetDateTime.of(2026, 12, 1, 8, 0, 0, 0, ZoneOffset.UTC);
        var last = Instant.parse("2026-12-15T09:30:00Z");
        when(operatorAccountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(auditLogRepository.summarizeApiKeyConsumers(eq(keyId.toString()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.<Object[]>of(new Object[] {userId, 12L, first, last}),
                        PageRequest.of(1, 1), 3));
        when(userQueryService.findById(userId)).thenReturn(Optional.of(User.builder()
                .id(userId).matricule("K48-B1-1").email("s@k48.io").name("Student").batch("B1")
                .passwordHash("h").status(UserStatus.ACTIVE).build()));

        var page = service.listApiConsumers(account.getId(), PageRequest.of(1, 1, Sort.by("name")));

        assertThat(page.getTotalElements()).isEqualTo(3);
        var consumer = page.getContent().get(0);
        assertThat(consumer.matricule()).isEqualTo("K48-B1-1");
        assertThat(consumer.totalCalls()).isEqualTo(12);
        assertThat(consumer.firstSeen()).isEqualTo(first.toInstant());
        assertThat(consumer.lastSeen()).isEqualTo(last);
    }

    @Test
    void clientSortIsNotPassedToTheNativeQuery() {
        var keyId = UUID.randomUUID();
        var account = OperatorAccount.builder().id(UUID.randomUUID()).name("Hub").ownedApiKeyId(keyId).build();
        when(operatorAccountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(auditLogRepository.summarizeApiKeyConsumers(keyId.toString(), PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(service.listApiConsumers(account.getId(), PageRequest.of(0, 20, Sort.by("email")))).isEmpty();
    }
}
