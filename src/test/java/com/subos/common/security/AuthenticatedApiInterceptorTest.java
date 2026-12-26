package com.subos.common.security;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;

import com.subos.common.exception.UnauthenticatedException;

class AuthenticatedApiInterceptorTest {

    private final AuthenticatedApiInterceptor interceptor = new AuthenticatedApiInterceptor();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsAnonymousRequestsToAnnotatedHandlers() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "anonymous",
                "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
        ));
        HandlerMethod handlerMethod = new HandlerMethod(new AnnotatedHandler(), "protectedEndpoint");

        assertThrows(UnauthenticatedException.class, () -> interceptor.preHandle(null, null, handlerMethod));
    }

    @Test
    void allowsAuthenticatedRequestsToAnnotatedHandlers() throws Exception {
        ApiPrincipal principal = new ApiPrincipal(UUID.randomUUID(), null, UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal,
                "token",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        ));
        HandlerMethod handlerMethod = new HandlerMethod(new AnnotatedHandler(), "protectedEndpoint");

        assertTrue(interceptor.preHandle(null, null, handlerMethod));
    }

    @Test
    void ignoresUnannotatedHandlers() throws Exception {
        HandlerMethod handlerMethod = new HandlerMethod(new PublicHandler(), "publicEndpoint");

        assertTrue(interceptor.preHandle(null, null, handlerMethod));
    }

    @Test
    void ignoresNonHandlerObjects() {
        assertTrue(interceptor.preHandle(null, null, new Object()));
    }

    @AuthenticatedApi
    static class AnnotatedHandler {

        public void protectedEndpoint() {
        }
    }

    static class PublicHandler {

        public void publicEndpoint() {
        }
    }
}
