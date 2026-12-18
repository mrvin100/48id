package io.k48.fortyeightid.operator.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

record OperatorSignInAppRequest(
        @NotBlank @Size(min = 2, max = 60) String name,
        @NotEmpty @Size(max = OperatorSignInAppService.MAX_URIS) List<@NotBlank String> redirectUris,
        @Size(max = OperatorSignInAppService.MAX_URIS) List<@NotBlank String> postLogoutRedirectUris) {
}
