package com.subos.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.config.AppProperties;

class JwtServiceTest {

    private static final String SECRET = "test-jwt-secret-with-at-least-32-bytes!!";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void createsAndParsesAccessToken() {
        UUID userId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        JwtService jwtService = jwtService(SECRET, NOW, Duration.ofHours(1));

        JwtService.IssuedToken issued = jwtService.createAccessToken(userId, projectId, "owner@example.com", "OWNER");
        JwtService.AccessTokenClaims claims = jwtService.parse(issued.value()).orElseThrow();

        assertEquals(userId, claims.userId());
        assertEquals(projectId, claims.projectId());
        assertEquals("owner@example.com", claims.email());
        assertEquals("OWNER", claims.role());
        assertEquals(issued.expiresAt(), claims.expiresAt());
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwtService = jwtService(SECRET, NOW, Duration.ofHours(1));
        JwtService.IssuedToken issued = jwtService.createAccessToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "owner@example.com",
                "OWNER"
        );

        assertTrue(jwtService.parse(issued.value() + "tampered").isEmpty());
        assertTrue(jwtService.parse("not-a-jwt").isEmpty());
        assertTrue(jwtService.parse(null).isEmpty());
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = jwtService(SECRET, NOW, Duration.ofMinutes(5));
        JwtService.IssuedToken issued = jwtService.createAccessToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "owner@example.com",
                "OWNER"
        );

        JwtService afterExpiry = jwtService(SECRET, NOW.plus(Duration.ofMinutes(6)), Duration.ofMinutes(5));

        assertTrue(afterExpiry.parse(issued.value()).isEmpty());
    }

    @Test
    void rejectsSecretShorterThan32Bytes() {
        AppProperties properties = properties("short-secret", Duration.ofHours(1));
        ObjectMapper objectMapper = new ObjectMapper();

        assertThrows(
                IllegalStateException.class,
                () -> new JwtService(properties, objectMapper, Clock.fixed(NOW, ZoneOffset.UTC))
        );
    }

    private JwtService jwtService(String secret, Instant instant, Duration expiration) {
        return new JwtService(
                properties(secret, expiration),
                new ObjectMapper(),
                Clock.fixed(instant, ZoneOffset.UTC)
        );
    }

    private AppProperties properties(String secret, Duration expiration) {
        return new AppProperties(
                new AppProperties.Security("X-API-Key", "X-Project-Id", secret, expiration),
                null,
                null,
                null,
                null,
                null
        );
    }
}
