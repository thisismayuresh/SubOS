package com.subos.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.auth.repository.UserAccountRepository;
import com.subos.config.AppProperties;
import com.subos.entity.UserAccount;

class JwtAuthenticationFilterTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String JWT_SECRET = "test-jwt-secret-with-at-least-32-bytes!!";

    private JwtService jwtService;
    private UserAccountRepository userAccountRepository;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties(
                new AppProperties.Security("X-API-Key", "X-Project-Id", JWT_SECRET, Duration.ofHours(1)),
                null,
                null,
                null,
                null,
                null
        );
        jwtService = new JwtService(
                properties,
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        userAccountRepository = mock(UserAccountRepository.class);
        filter = new JwtAuthenticationFilter(jwtService, userAccountRepository, new ObjectMapper());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesValidBearerToken() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(userId);
        when(user.getProjectId()).thenReturn(projectId);
        when(user.getEmail()).thenReturn("owner@example.com");
        when(user.isActive()).thenReturn(true);
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(user));
        String token = jwtService.createAccessToken(userId, projectId, "owner@example.com", "OWNER").value();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/projects");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        ApiPrincipal principal = (ApiPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(projectId, principal.projectId());
        assertEquals(userId, principal.userId());
        assertTrue(principal.isUserAuthenticated());
    }

    @Test
    void returnsUnauthorizedForInvalidBearerToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/projects");
        request.addHeader("Authorization", "Bearer invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("UNAUTHENTICATED"));
        assertEquals(null, SecurityContextHolder.getContext().getAuthentication());
    }
}
