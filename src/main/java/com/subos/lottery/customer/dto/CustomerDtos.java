package com.subos.lottery.customer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.lottery.customer.entity.Customer;

public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 120) String externalId,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 500) String address,
            @Size(max = 80) String planCode,
            @Size(max = 32) String referralCode
    ) {
    }

    public record UpdateCustomerRequest(
            @Size(max = 120) String name,
            @Email @Size(max = 255) String email,
            @Size(max = 500) String address
    ) {
    }

    public record CustomerResponse(
            UUID id,
            UUID projectId,
            String externalId,
            String name,
            String email,
            String address,
            String referralCode,
            UUID referredByCustomerId,
            BigDecimal walletAvailableUnits,
            BigDecimal walletHeldUnits,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static CustomerResponse from(
                Customer customer,
                BigDecimal walletAvailableUnits,
                BigDecimal walletHeldUnits
        ) {
            return new CustomerResponse(
                    customer.getId(),
                    customer.getProjectId(),
                    customer.getExternalId(),
                    customer.getName(),
                    customer.getEmail(),
                    customer.getAddress(),
                    customer.getReferralCode(),
                    customer.getReferredByCustomerId(),
                    walletAvailableUnits,
                    walletHeldUnits,
                    customer.getCreatedAt(),
                    customer.getUpdatedAt()
            );
        }
    }
}
