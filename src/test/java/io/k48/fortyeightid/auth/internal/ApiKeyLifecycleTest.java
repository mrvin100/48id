package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.ApiKey;
import io.k48.fortyeightid.shared.exception.ApiKeyNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApiKeyLifecycleTest {

    @Mock
    private ApiKeyRepository apiKeyRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private ApiKeyService service;

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void createStoresOnlyTheHashAndReturnsTheRawKeyOnce() throws Exception {
        var adminId = UUID.randomUUID();
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(inv -> {
            ApiKey key = inv.getArgument(0);
            key.setId(UUID.randomUUID());
            return key;
        });

        var result = service.createApiKey("48Hub", "Hub backend", adminId);

        var saved = ArgumentCaptor.forClass(ApiKey.class);
        verify(apiKeyRepository).save(saved.capture());
        assertThat(result.rawKey()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(saved.getValue().getKeyHash()).isEqualTo(sha256(result.rawKey()));
        assertThat(saved.getValue().getKeyHash()).isNotEqualTo(result.rawKey());
        verify(auditService).log(eq(adminId), eq("API_KEY_CREATED"), anyMap());
    }

    @Test
    void twoKeysAreNeverTheSame() {
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(inv -> {
            ApiKey key = inv.getArgument(0);
            key.setId(UUID.randomUUID());
            return key;
        });

        var first = service.createApiKey("a", null, UUID.randomUUID()).rawKey();
        var second = service.createApiKey("b", null, UUID.randomUUID()).rawKey();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void rotateReplacesTheHashAndAudits() throws Exception {
        var id = UUID.randomUUID();
        var key = ApiKey.builder().id(id).appName("48Hub").keyHash("old-hash").build();
        when(apiKeyRepository.findById(id)).thenReturn(Optional.of(key));

        var result = service.rotateApiKey(id, UUID.randomUUID());

        assertThat(key.getKeyHash()).isEqualTo(sha256(result.rawKey()));
        assertThat(result.applicationName()).isEqualTo("48Hub");
        verify(apiKeyRepository).save(key);
        verify(auditService).log(any(UUID.class), eq("API_KEY_ROTATED"), anyMap());
    }

    @Test
    void revokeDeletesTheKeyAndAudits() {
        var id = UUID.randomUUID();
        when(apiKeyRepository.findById(id)).thenReturn(
                Optional.of(ApiKey.builder().id(id).appName("48Hub").keyHash("h").build()));

        service.revokeApiKey(id, UUID.randomUUID());

        verify(apiKeyRepository).deleteById(id);
        verify(auditService).log(any(UUID.class), eq("API_KEY_REVOKED"), anyMap());
    }

    @Test
    void unknownKeyCannotBeRevokedOrRotated() {
        var id = UUID.randomUUID();
        when(apiKeyRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revokeApiKey(id, UUID.randomUUID()))
                .isInstanceOf(ApiKeyNotFoundException.class);
        assertThatThrownBy(() -> service.rotateApiKey(id, UUID.randomUUID()))
                .isInstanceOf(ApiKeyNotFoundException.class);
        verify(apiKeyRepository, never()).deleteById(id);
    }
}
