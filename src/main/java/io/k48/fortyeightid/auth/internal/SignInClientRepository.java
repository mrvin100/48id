package io.k48.fortyeightid.auth.internal;

import io.k48.fortyeightid.auth.SignInAppDirectory;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

/**
 * The apps that may sign people in: first-party apps from configuration (48hub),
 * then the apps of operator teams, read each time from their directory so that a
 * change or a disabled app takes effect at once, without a restart. Operator apps
 * show a consent screen; first-party apps do not.
 */
class SignInClientRepository implements RegisteredClientRepository {

    /** Client setting that holds the name of the operator team owning the app. */
    static final String TEAM_NAME = "fortyeightid.team-name";

    private final Map<String, RegisteredClient> firstParty;
    private final ObjectProvider<SignInAppDirectory> directory;
    private final TokenSettings tokenSettings;

    SignInClientRepository(Map<String, RegisteredClient> firstParty,
                           ObjectProvider<SignInAppDirectory> directory,
                           JwtConfig jwtConfig) {
        this.firstParty = Map.copyOf(firstParty);
        this.directory = directory;
        this.tokenSettings = tokenSettings(jwtConfig);
    }

    static TokenSettings tokenSettings(JwtConfig jwtConfig) {
        return TokenSettings.builder()
                .accessTokenTimeToLive(Duration.ofSeconds(jwtConfig.getAccessTokenExpiry()))
                .refreshTokenTimeToLive(Duration.ofSeconds(jwtConfig.getRefreshTokenExpiry()))
                .reuseRefreshTokens(false)
                .build();
    }

    boolean isFirstParty(String clientId) {
        return clientId != null && firstParty.containsKey(clientId);
    }

    @Override
    public void save(RegisteredClient registeredClient) {
        throw new UnsupportedOperationException("Sign-in apps are managed by configuration or by operator teams.");
    }

    @Override
    public RegisteredClient findById(String id) {
        // Every app uses its client id as its registered id.
        return findByClientId(id);
    }

    @Override
    public RegisteredClient findByClientId(String clientId) {
        if (clientId == null) {
            return null;
        }
        var configured = firstParty.get(clientId);
        if (configured != null) {
            return configured;
        }
        var apps = directory.getIfAvailable();
        if (apps == null) {
            return null;
        }
        return apps.findByClientId(clientId).map(this::toRegisteredClient).orElse(null);
    }

    private RegisteredClient toRegisteredClient(SignInAppDirectory.SignInApp app) {
        return RegisteredClient.withId(app.clientId())
                .clientId(app.clientId())
                .clientName(app.name())
                .clientSecret(app.clientSecretHash())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(uris -> uris.addAll(app.redirectUris()))
                .postLogoutRedirectUris(uris -> uris.addAll(nonNull(app.postLogoutRedirectUris())))
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .scope(OidcScopes.EMAIL)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(true)
                        .setting(TEAM_NAME, app.teamName() == null ? "" : app.teamName())
                        .build())
                .tokenSettings(tokenSettings)
                .build();
    }

    private static List<String> nonNull(List<String> values) {
        return values == null ? List.of() : values;
    }
}
