package io.k48.fortyeightid.shared.config;

import io.k48.fortyeightid.audit.AuditService;
import io.k48.fortyeightid.auth.ApiKeyAuthFilter;
import io.k48.fortyeightid.auth.ApiKeyManagementPort;
import io.k48.fortyeightid.auth.JwtAuthenticationFilter;
import io.k48.fortyeightid.auth.JwtValidationPort;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.PermissionsPolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
                    + "font-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'";

    // The API reference page starts Scalar with an inline script whose settings change per
    // environment, so that one page allows inline scripts. It still loads nothing from
    // other origins.
    private static final String API_REFERENCE_CONTENT_SECURITY_POLICY =
            "default-src 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data:; font-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; "
                    + "base-uri 'none'; form-action 'self'";

    private static final RequestMatcher API_REFERENCE_PAGE =
            PathPatternRequestMatcher.withDefaults().matcher("/api/v1/docs");


    @Value("${fortyeightid.api.prefix}")
    private String apiPrefix;

    @Value("${fortyeightid.cors.allowed-origins:http://localhost:3000}")
    private String corsAllowedOrigins;

    private final ProblemDetailAuthenticationEntryPoint authenticationEntryPoint;
    private final ProblemDetailAccessDeniedHandler accessDeniedHandler;
    private final JwtValidationPort jwtValidationPort;
    private final ApiKeyManagementPort apiKeyManagementPort;
    private final AuditService auditService;
    private final RateLimitBucketStore rateLimitBucketStore;
    private final io.github.bucket4j.BucketConfiguration loginRateLimit;
    private final io.github.bucket4j.BucketConfiguration forgotPasswordRateLimit;
    private final io.github.bucket4j.BucketConfiguration globalIpRateLimit;

    public SecurityConfig(ProblemDetailAuthenticationEntryPoint authenticationEntryPoint,
                          ProblemDetailAccessDeniedHandler accessDeniedHandler,
                          JwtValidationPort jwtValidationPort,
                          ApiKeyManagementPort apiKeyManagementPort,
                          AuditService auditService,
                          RateLimitBucketStore rateLimitBucketStore,
                          io.github.bucket4j.BucketConfiguration loginRateLimit,
                          io.github.bucket4j.BucketConfiguration forgotPasswordRateLimit,
                          io.github.bucket4j.BucketConfiguration globalIpRateLimit) {
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.jwtValidationPort = jwtValidationPort;
        this.apiKeyManagementPort = apiKeyManagementPort;
        this.auditService = auditService;
        this.rateLimitBucketStore = rateLimitBucketStore;
        this.loginRateLimit = loginRateLimit;
        this.forgotPasswordRateLimit = forgotPasswordRateLimit;
        this.globalIpRateLimit = globalIpRateLimit;
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(jwtValidationPort);
    }

    @Bean
    public ApiKeyAuthFilter apiKeyAuthFilter() {
        return new ApiKeyAuthFilter(apiKeyManagementPort, auditService);
    }

    // Not @Bean — prevents Tomcat from registering these as servlet filters
    // independently, which causes GenericFilterBean logger NPE on double-init
    private RateLimitFilter rateLimitFilter() {
        return new RateLimitFilter(rateLimitBucketStore, loginRateLimit, forgotPasswordRateLimit, globalIpRateLimit, apiPrefix);
    }

    private CacheControlFilter cacheControlFilter() {
        return new CacheControlFilter();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                // The ungrouped document lists every route; only the groups are published.
                .requestMatchers("/api-docs").denyAll()
                .requestMatchers("/api/v1/docs", "/api/v1/docs/**", "/api-docs/*").permitAll()
                .requestMatchers("/.well-known/jwks.json").permitAll()
                .requestMatchers(
                        apiPrefix + "/auth/login",
                        apiPrefix + "/auth/refresh",
                        apiPrefix + "/auth/forgot-password",
                        apiPrefix + "/auth/reset-password",
                        apiPrefix + "/auth/activate-account",
                        apiPrefix + "/auth/accept-operator-invite",
                        apiPrefix + "/auth/bootstrap",
                        apiPrefix + "/auth/bootstrap/available"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .headers(headers -> headers
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        new NegatedRequestMatcher(API_REFERENCE_PAGE), new ContentSecurityPolicyHeaderWriter(CONTENT_SECURITY_POLICY)))
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        API_REFERENCE_PAGE, new ContentSecurityPolicyHeaderWriter(API_REFERENCE_CONTENT_SECURITY_POLICY)))
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .addHeaderWriter(new PermissionsPolicyHeaderWriter("camera=(), microphone=(), geolocation=(), payment=()"))
            )
            .addFilterBefore(cacheControlFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(rateLimitFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(apiKeyAuthFilter(), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList(corsAllowedOrigins.split(",")));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "X-API-Key"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "X-RateLimit-Limit", "X-RateLimit-Remaining", "X-RateLimit-Reset"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
