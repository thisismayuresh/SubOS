package com.subos.usage.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.subos.entity.UsageEvent;
import com.subos.usage.enums.UsageOperation;

public final class UsageDtos {

    private UsageDtos() {
    }

    public record CreateUsageEventRequest(
            @NotBlank @JsonAlias("userId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            BigDecimal units,
            JsonNode metadata
    ) {
    }

    public record AddUsageEventRequest(
            @NotBlank @JsonAlias("userId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal units,
            JsonNode metadata
    ) {
    }

    public record ResetUsageEventRequest(
            @NotBlank @JsonAlias("userId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            @NotNull @DecimalMin("0.0") BigDecimal resetValue,
            JsonNode metadata
    ) {
    }

    public record UsageEventResponse(
            UUID id,
            UUID userId,
            UUID membershipId,
            UUID billableMetricId,
            Instant timestamp,
            UsageOperation operation,
            BigDecimal units,
            BigDecimal unitsUsed,
            BigDecimal consumedUnits,
            Object availableUnits,
            BigDecimal charge,
            JsonNode metadata,
            Instant createdAt
    ) {

        public static UsageEventResponse from(
                UsageEvent event,
                BigDecimal unitsUsed,
                BigDecimal consumedUnits,
                Object availableUnits,
                BigDecimal charge
        ) {
            return new UsageEventResponse(
                    event.getId(),
                    event.getUserId(),
                    event.getMembershipId(),
                    event.getBillableMetricId(),
                    event.getTimestamp(),
                    event.getOperation(),
                    event.getUnits(),
                    unitsUsed,
                    consumedUnits,
                    availableUnits,
                    charge,
                    event.getMetadata(),
                    event.getCreatedAt()
            );
        }
    }

    public record UsageCheckResponse(
            String billableMetricCode,
            boolean available,
            BigDecimal requestedUnits,
            Object availableUnits,
            BigDecimal usedUnits,
            BigDecimal charge
    ) {
    }
}
