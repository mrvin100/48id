package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.shared.exception.OperatorOwnershipRequiredException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OperatorDashboardControllerTest {

    @Mock private OperatorAccountService operatorAccountService;
    @Mock private OperatorTrafficService operatorTrafficService;
    @InjectMocks private OperatorDashboardController operatorDashboardController;

    @Test
    void returnsTheFiguresOfTheCallersAccount() {
        var accountId = UUID.randomUUID();
        var callerId = UUID.randomUUID();
        var figures = new OperatorDashboardResponse(3, 2, 1, 40, 9);
        when(operatorTrafficService.getDashboardForAccount(accountId)).thenReturn(figures);

        var response = operatorDashboardController.getDashboardMetrics(accountId, callerId.toString());

        assertThat(response.getBody()).isEqualTo(figures);
    }

    @Test
    void refusesACallerWhoIsNotAnActiveMember() {
        var accountId = UUID.randomUUID();
        var callerId = UUID.randomUUID();
        doThrow(new OperatorOwnershipRequiredException("not a member"))
                .when(operatorAccountService).requireActiveMember(accountId, callerId);

        assertThatThrownBy(() ->
                operatorDashboardController.getDashboardMetrics(accountId, callerId.toString()))
                .isInstanceOf(OperatorOwnershipRequiredException.class);
        verifyNoInteractions(operatorTrafficService);
    }
}
