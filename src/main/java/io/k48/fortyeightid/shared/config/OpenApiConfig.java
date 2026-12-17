package io.k48.fortyeightid.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.ArrayList;
import java.util.List;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI documents and the Scalar API reference.
 *
 * <p>The {@code integration} group covers what another K48 application needs to sign
 * people in through 48ID and check their identity. It is published in every
 * environment. The {@code operations} group covers the admin and operator routes used by
 * the 48ID portal; it is turned off in production so the public reference shows only
 * the integration surface.
 */
@Configuration
public class OpenApiConfig {

    static final String INTEGRATION_GROUP = "integration";
    static final String OPERATIONS_GROUP = "operations";

    @Value("${fortyeightid.openapi.servers:http://localhost:8080}")
    private String openApiServers;

    @Value("${fortyeightid.api.prefix:/api/v1}")
    private String apiPrefix;

    @Value("${fortyeightid.openapi.integration-paths}")
    private String[] integrationPaths;

    @Bean
    public GroupedOpenApi integrationApi() {
        return GroupedOpenApi.builder()
                .group(INTEGRATION_GROUP)
                .displayName("Integration")
                .pathsToMatch(integrationPaths)
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "fortyeightid.openapi.operations-docs-enabled", havingValue = "true", matchIfMissing = true)
    public GroupedOpenApi operationsApi() {
        return GroupedOpenApi.builder()
                .group(OPERATIONS_GROUP)
                .displayName("Operations (admin and operator)")
                .pathsToMatch(apiPrefix + "/**")
                .build();
    }

    @Bean
    public OpenAPI customOpenAPI() {
        // Build servers list from configuration, skipping blank entries
        List<Server> servers = new ArrayList<>();
        for (String serverUrl : openApiServers.split(",")) {
            String trimmed = serverUrl.trim();
            if (!trimmed.isEmpty()) {
                servers.add(new Server().url(trimmed));
            }
        }
        
        // Add localhost by default if no valid servers were configured
        if (servers.isEmpty()) {
            servers.add(new Server().url("http://localhost:8080").description("Local development server"));
        }

        return new OpenAPI()
                .info(new Info()
                        .title("48ID API")
                        .version("0.1.0")
                        .description("Centralized identity and authentication platform for the K48 ecosystem")
                        .contact(new Contact()
                                .name("K48 Team")
                                .email("support@k48.io"))
                        .license(new License()
                                .name("K48 License")
                                .url("https://k48.io/license")))
                .servers(servers)
                .components(new Components()
                        .addSecuritySchemes("bearer-jwt", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .in(SecurityScheme.In.HEADER)
                                .name("Authorization")
                                .description("Enter JWT Bearer token"))
                        .addSecuritySchemes("api-key", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")
                                .description("Enter API key for external applications")))
                // Add separate security requirements for OR logic (either JWT OR API key)
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"))
                .addSecurityItem(new SecurityRequirement().addList("api-key"));
    }
}
