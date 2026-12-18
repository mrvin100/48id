package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorSignInAppControllerTest {

    @Mock private OperatorSignInAppService service;
    @InjectMocks private OperatorSignInAppController controller;

    private final UUID accountId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void create_returns201WithTheSecretOnce() {
        var request = new OperatorSignInAppRequest("Club app", List.of("https://club.example/cb"), List.of());
        var view = view();
        when(service.create(accountId, userId, request)).thenReturn(new OperatorSignInAppService.Created(view, "secret"));

        var response = controller.create(request, accountId, userId.toString());

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody().clientSecret()).isEqualTo("secret");
        assertThat(response.getBody().app().clientId()).isEqualTo("op_abc");
    }

    @Test
    void delete_returns204() {
        var appId = UUID.randomUUID();

        var response = controller.delete(appId, accountId, userId.toString());

        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(service).delete(accountId, appId, userId);
    }

    @Test
    void setEnabled_passesTheFlag() {
        var appId = UUID.randomUUID();
        when(service.setEnabled(accountId, appId, userId, false)).thenReturn(view());

        controller.setEnabled(appId, new OperatorSignInAppController.EnabledRequest(false), accountId, userId.toString());

        verify(service).setEnabled(accountId, appId, userId, false);
    }

    private OperatorSignInAppView view() {
        return new OperatorSignInAppView(UUID.randomUUID(), "Club app", "op_abc", List.of("https://club.example/cb"),
                List.of(), true, Instant.now(), Instant.now(), null);
    }
}
