package io.k48.fortyeightid.operator.internal;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${fortyeightid.api.prefix}/operator/dashboard")
@PreAuthorize("hasRole('OPERATOR')")
@RequiredArgsConstructor
class OperatorDashboardController {

    private final OperatorAccountService operatorAccountService;
    private final OperatorTrafficService operatorTrafficService;

    @GetMapping("/metrics")
    ResponseEntity<OperatorDashboardResponse> getDashboardMetrics(
            @RequestParam UUID accountId,
            @AuthenticationPrincipal String callerId) {

        operatorAccountService.requireActiveMember(accountId, UUID.fromString(callerId));
        return ResponseEntity.ok(operatorTrafficService.getDashboardForAccount(accountId));
    }
}
