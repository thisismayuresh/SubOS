package com.subos.auth.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.entity.AuthToken;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record UpdateAuthRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 255) String value
    ) {
    }

    public record AuthTokenResponse(
            UUID id,
            UUID projectId,
            String name,
            Instant updatedAt
    ) {

        public static AuthTokenResponse from(AuthToken authToken) {
            return new AuthTokenResponse(
                    authToken.getId(),
                    authToken.getProjectId(),
                    authToken.getName(),
                    authToken.getUpdatedAt()
            );
        }
    }

    public record UpdateAuthResponse(String name, String message) {
    }

    public record SignupRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @Size(max = 120) String fullName,
            @Size(max = 120) String projectName
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 200) String password
    ) {
    }

    public record AuthResponse(
            String accessToken,
            String tokenType,
            Instant expiresAt,
            UUID userId,
            String email,
            String fullName,
            UUID projectId,
            String projectName,
            String role,
            String apiKey
    ) {
    }
}
