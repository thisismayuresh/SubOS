package com.subos.user.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.entity.User;

public final class UserDtos {

    private UserDtos() {
    }

    public record CreateUserRequest(
            @NotBlank @Size(max = 120) String externalId,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 500) String address,
            @Size(max = 80) String planCode,
            @Size(max = 32) String referralCode
    ) {
    }

    public record UpdateUserRequest(
            @Size(max = 120) String name,
            @Email @Size(max = 255) String email,
            @Size(max = 500) String address
    ) {
    }

    public record UserResponse(
            UUID id,
            UUID projectId,
            String externalId,
            String name,
            String email,
            String address,
            String referralCode,
            UUID referredByUserId,
            BigDecimal walletAvailableUnits,
            BigDecimal walletHeldUnits,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static UserResponse from(
                User user,
                BigDecimal walletAvailableUnits,
                BigDecimal walletHeldUnits
        ) {
            return new UserResponse(
                    user.getId(),
                    user.getProjectId(),
                    user.getExternalId(),
                    user.getName(),
                    user.getEmail(),
                    user.getAddress(),
                    user.getReferralCode(),
                    user.getReferredByUserId(),
                    walletAvailableUnits,
                    walletHeldUnits,
                    user.getCreatedAt(),
                    user.getUpdatedAt()
            );
        }
    }
}
