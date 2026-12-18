package io.k48.fortyeightid.auth.internal;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import io.github.bucket4j.BucketConfiguration;
import io.k48.fortyeightid.identity.UserQueryService;
import io.k48.fortyeightid.shared.config.RateLimitBucketStore;
import io.k48.fortyeightid.shared.config.RateLimitFilter;
import io.k48.fortyeightid.auth.SignInAppDirectory;
import java.net.URI;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

/**
 * OpenID Connect provider for first-party apps such as 48hub: authorization code with
 * PKCE, refresh tokens and RP-initiated logout. People type their password only on
 * the 48ID sign-in page, never in the app.
 *
 * <p>Two filter chains come before the stateless API chain: one for the OAuth2 and OIDC
 * endpoints, one for the sign-in page, which keeps a short session (in Redis) between
 * the authorization request and the redirect back to the app. Tokens are signed with
 * the same key and issuer as the JSON login, so the existing JWKS verifies both.
 */
@Configuration
class AuthorizationServerConfig {

    static final String SIGN_IN_PAGE = "/login";
    static final String KEY_ID = "48id-key-1";
    static final String CONSENT_PAGE = "/oauth2/consent";

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http, JWKSource<SecurityContext> jwkSource)
            throws Exception {
        var authorizationServer = OAuth2AuthorizationServerConfigurer.authorizationServer();
        JwtDecoder userInfoDecoder = OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);

        http
            .securityMatcher(authorizationServer.getEndpointsMatcher())
            .with(authorizationServer, server -> server
                .authorizationEndpoint(endpoint -> endpoint.consentPage(CONSENT_PAGE))
                .oidc(Customizer.withDefaults()))
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            // The OIDC user info endpoint takes the access token as a bearer token.
            .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.decoder(userInfoDecoder)))
            .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint(SIGN_IN_PAGE),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain signInSecurityFilterChain(HttpSecurity http,
                                                  AuthService authService,
                                                  OidcProperties oidcProperties,
                                                  RateLimitBucketStore rateLimitBucketStore,
                                                  BucketConfiguration loginRateLimit,
                                                  BucketConfiguration forgotPasswordRateLimit,
                                                  BucketConfiguration globalIpRateLimit,
                                                  @Value("${fortyeightid.api.prefix}") String apiPrefix) throws Exception {
        var successHandler = new SavedRequestAwareAuthenticationSuccessHandler();
        // Opened directly, with no app waiting for the person, the page sends them to
        // the 48ID portal once they are signed in.
        successHandler.setDefaultTargetUrl(hasText(oidcProperties.getPortalUrl())
                ? oidcProperties.getPortalUrl() : SIGN_IN_PAGE + "?signed_in");

        http
            .securityMatcher(SIGN_IN_PAGE, CONSENT_PAGE)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(CONSENT_PAGE).authenticated()
                .anyRequest().permitAll())
            .exceptionHandling(ex -> ex.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint(SIGN_IN_PAGE)))
            .authenticationManager(new ProviderManager(new SignInAuthenticationProvider(authService)))
            .formLogin(form -> form
                .loginPage(SIGN_IN_PAGE)
                .usernameParameter("matricule")
                .passwordParameter("password")
                .successHandler(successHandler)
                .failureHandler(new SignInFailureHandler(SIGN_IN_PAGE)))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
            .addFilterBefore(new RateLimitFilter(rateLimitBucketStore, loginRateLimit, forgotPasswordRateLimit,
                    globalIpRateLimit, apiPrefix), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * After a form on the sign-in or consent page is sent, the browser follows redirects
     * to the app's callback, and browsers check those redirects against form-action. So
     * the page lists the first-party apps' origins and the origins of the app being
     * signed in to, and nothing else. The pages set it themselves, since the app
     * changes from one request to the next.
     */
    static String signInContentSecurityPolicy(OidcProperties oidcProperties, Collection<String> appRedirectUris) {
        Set<String> formTargets = new LinkedHashSet<>();
        formTargets.add("'self'");
        java.util.stream.Stream.concat(
                        oidcProperties.getClients().values().stream()
                                .filter(OidcProperties.Client::isConfigured)
                                .flatMap(client -> client.getRedirectUris().stream()),
                        appRedirectUris.stream())
                .map(AuthorizationServerConfig::origin)
                .filter(AuthorizationServerConfig::hasText)
                .forEach(formTargets::add);
        return "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; "
                + "form-action " + String.join(" ", formTargets) + "; "
                + "frame-ancestors 'none'; base-uri 'none'";
    }

    private static String origin(String uri) {
        try {
            var parsed = URI.create(uri.trim());
            if (parsed.getScheme() == null || parsed.getHost() == null) {
                return null;
            }
            return parsed.getScheme() + "://" + parsed.getHost() + (parsed.getPort() == -1 ? "" : ":" + parsed.getPort());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Bean
    JWKSource<SecurityContext> jwkSource(JwtConfig jwtConfig) {
        var rsaKey = new RSAKey.Builder(jwtConfig.getRsaPublicKey())
                .privateKey(jwtConfig.getRsaPrivateKey())
                .keyID(KEY_ID)
                .build();
        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings(JwtConfig jwtConfig) {
        return AuthorizationServerSettings.builder()
                .issuer(jwtConfig.getIssuer())
                .build();
    }

    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> oidcTokenCustomizer(UserQueryService userQueryService) {
        return new OidcTokenCustomizer(userQueryService);
    }

    @Bean
    OAuth2AuthorizationConsentService oauth2AuthorizationConsentService(JdbcTemplate jdbcTemplate,
                                                                       RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    OAuth2AuthorizationService oauth2AuthorizationService(JdbcTemplate jdbcTemplate,
                                                         RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    SignInClientRepository registeredClientRepository(OidcProperties oidcProperties,
                                                      JwtConfig jwtConfig,
                                                      PasswordEncoder passwordEncoder,
                                                      ObjectProvider<SignInAppDirectory> signInAppDirectory) {
        Map<String, RegisteredClient> byId = new LinkedHashMap<>();
        oidcProperties.getClients().forEach((name, client) -> {
            if (!client.isConfigured()) {
                return;
            }
            var registered = toRegisteredClient(name, client, jwtConfig, passwordEncoder);
            byId.put(registered.getId(), registered);
        });
        return new SignInClientRepository(byId, signInAppDirectory, jwtConfig);
    }

    static RegisteredClient toRegisteredClient(String name, OidcProperties.Client client, JwtConfig jwtConfig,
                                               PasswordEncoder passwordEncoder) {
        var clientId = client.getClientId().trim();
        return RegisteredClient.withId(clientId)
                .clientId(clientId)
                .clientName(hasText(client.getDisplayName()) ? client.getDisplayName() : name)
                .clientSecret(passwordEncoder.encode(client.getClientSecret()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(uris -> client.getRedirectUris().stream().map(String::trim).filter(AuthorizationServerConfig::hasText).forEach(uris::add))
                .postLogoutRedirectUris(uris -> client.getPostLogoutRedirectUris().stream().map(String::trim).filter(AuthorizationServerConfig::hasText).forEach(uris::add))
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .scope(OidcScopes.EMAIL)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(SignInClientRepository.tokenSettings(jwtConfig))
                .build();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

}
