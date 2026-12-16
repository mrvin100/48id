package io.k48.fortyeightid.operator.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.k48.fortyeightid.auth.ApiKeyAuthentication;
import java.util.List;
import java.util.UUID;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.Test;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Who may manage operator accounts (create, list, invite, delete). */
class StudentOperatorControllerSecurityTest {

    private final String rule = StudentOperatorController.class.getAnnotation(PreAuthorize.class).value();

    private boolean allows(Authentication authentication) throws Exception {
        var invocation = mock(MethodInvocation.class);
        when(invocation.getThis()).thenReturn(new Object());
        when(invocation.getMethod()).thenReturn(Object.class.getMethod("toString"));
        when(invocation.getArguments()).thenReturn(new Object[0]);
        var context = new DefaultMethodSecurityExpressionHandler()
                .createEvaluationContext(() -> authentication, invocation);
        return Boolean.TRUE.equals(new SpelExpressionParser().parseExpression(rule).getValue(context, Boolean.class));
    }

    @Test
    void signedInUsersCanManageTheirOperatorAccounts() throws Exception {
        var student = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT")));
        assertThat(allows(student)).isTrue();
    }

    @Test
    void applicationsCallingWithAnApiKeyCannot() throws Exception {
        assertThat(allows(new ApiKeyAuthentication(UUID.randomUUID(), "48Hub"))).isFalse();
    }
}
