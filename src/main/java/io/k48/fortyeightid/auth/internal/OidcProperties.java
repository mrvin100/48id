package io.k48.fortyeightid.auth.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Apps that sign their users in through 48ID with OpenID Connect (authorization code
 * with PKCE). Each client is registered at startup from configuration; a client with
 * no id or no secret is skipped, so a deployment without OIDC apps runs unchanged.
 */
@Configuration
@ConfigurationProperties(prefix = "fortyeightid.oidc")
@Getter
@Setter
class OidcProperties {

    /** Where people change a temporary password or reset a forgotten one (48id-web). */
    private String portalUrl;

    private Map<String, Client> clients = new LinkedHashMap<>();

    @Getter
    @Setter
    static class Client {
        private String clientId;
        private String clientSecret;
        /** Name shown on the sign-in page, for example "48hub". */
        private String displayName;
        private List<String> redirectUris = new ArrayList<>();
        private List<String> postLogoutRedirectUris = new ArrayList<>();

        boolean isConfigured() {
            return clientId != null && !clientId.isBlank()
                    && clientSecret != null && !clientSecret.isBlank()
                    && !redirectUris.isEmpty();
        }
    }
}
