package com.subos.common.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.config.AppProperties;

@Service
public class JwtService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final int MIN_SECRET_BYTES = 32;
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final byte[] secret;
    private final Duration expiration;

    public JwtService(AppProperties appProperties, ObjectMapper objectMapper, Clock clock) {
        AppProperties.Security security = appProperties == null ? null : appProperties.security();
        if (security == null || !StringUtils.hasText(security.jwtSecret())) {
            throw new IllegalStateException("subos.security.jwt-secret must be configured.");
        }
        byte[] secretBytes = security.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("subos.security.jwt-secret must be at least 32 bytes.");
        }
        Duration configuredExpiration = security.jwtExpiration();
        if (configuredExpiration == null || configuredExpiration.isZero() || configuredExpiration.isNegative()) {
            throw new IllegalStateException("subos.security.jwt-expiration must be a positive duration.");
        }
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.secret = secretBytes;
        this.expiration = configuredExpiration;
    }

    public IssuedToken createAccessToken(UUID userId, UUID projectId, String email, String role) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(expiration);

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", "subos");
        claims.put("sub", userId.toString());
        claims.put("project", projectId.toString());
        claims.put("email", email);
        claims.put("role", role);
        claims.put("iat", issuedAt.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());

        try {
            String encodedHeader = encode(HEADER_JSON.getBytes(StandardCharsets.UTF_8));
            String encodedPayload = encode(objectMapper.writeValueAsBytes(claims));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = encode(sign(signingInput.getBytes(StandardCharsets.US_ASCII)));
            return new IssuedToken(signingInput + "." + signature, expiresAt);
        } catch (IOException | GeneralSecurityException exception) {
            throw new IllegalStateException("Failed to create access token.", exception);
        }
    }

    public Optional<AccessTokenClaims> parse(String token) {
        if (!StringUtils.hasText(token)) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            JsonNode header = objectMapper.readTree(BASE64_URL_DECODER.decode(parts[0]));
            if (!"HS256".equals(header.path("alg").asText())) {
                return Optional.empty();
            }

            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(signingInput.getBytes(StandardCharsets.US_ASCII));
            byte[] providedSignature = BASE64_URL_DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSignature, providedSignature)) {
                return Optional.empty();
            }

            JsonNode payload = objectMapper.readTree(BASE64_URL_DECODER.decode(parts[1]));
            UUID userId = UUID.fromString(payload.path("sub").asText());
            UUID projectId = UUID.fromString(payload.path("project").asText());
            String email = payload.path("email").asText(null);
            if (!StringUtils.hasText(email)) {
                return Optional.empty();
            }
            String role = payload.path("role").asText("USER");
            Instant expiresAt = Instant.ofEpochSecond(payload.path("exp").asLong(0));
            if (!expiresAt.isAfter(clock.instant())) {
                return Optional.empty();
            }
            return Optional.of(new AccessTokenClaims(userId, projectId, email, role, expiresAt));
        } catch (IllegalArgumentException | IOException | GeneralSecurityException exception) {
            return Optional.empty();
        }
    }

    private String encode(byte[] bytes) {
        return BASE64_URL_ENCODER.encodeToString(bytes);
    }

    private byte[] sign(byte[] input) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
        return mac.doFinal(input);
    }

    public record IssuedToken(String value, Instant expiresAt) {
    }

    public record AccessTokenClaims(
            UUID userId,
            UUID projectId,
            String email,
            String role,
            Instant expiresAt
    ) {
    }
}
