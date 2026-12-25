package com.subos.lottery.auth.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.lottery.auth.entity.AuthToken;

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
}
