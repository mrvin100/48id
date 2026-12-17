package io.k48.fortyeightid.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class OpenApiConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OpenApiConfig.class)
            .withPropertyValues(
                    "fortyeightid.api.prefix=/api/v1",
                    "fortyeightid.openapi.integration-paths=/api/v1/auth/login,/api/v1/auth/verify-token,/.well-known/jwks.json");

    @Test
    void integrationGroupListsOnlyTheIntegrationRoutes() {
        runner.run(context -> {
            var integration = context.getBean("integrationApi", GroupedOpenApi.class);
            assertThat(integration.getGroup()).isEqualTo("integration");
            assertThat(integration.getPathsToMatch())
                    .containsExactly("/api/v1/auth/login", "/api/v1/auth/verify-token", "/.well-known/jwks.json");
        });
    }

    @Test
    void operationsGroupIsPublishedByDefault() {
        runner.run(context -> {
            var operations = context.getBean("operationsApi", GroupedOpenApi.class);
            assertThat(operations.getGroup()).isEqualTo("operations");
            assertThat(operations.getPathsToMatch()).containsExactly("/api/v1/**");
        });
    }

    @Test
    void operationsGroupIsLeftOutWhenTurnedOff() {
        runner.withPropertyValues("fortyeightid.openapi.operations-docs-enabled=false")
                .run(context -> {
                    assertThat(context).hasBean("integrationApi");
                    assertThat(context).doesNotHaveBean("operationsApi");
                });
    }
}
