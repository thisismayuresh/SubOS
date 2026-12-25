package com.subos.lottery.usage.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.subos.lottery.entity.UsageEvent;
import com.subos.lottery.usage.enums.UsageOperation;

public final class UsageDtos {

    private UsageDtos() {
    }

    public record CreateUsageEventRequest(
            @NotBlank @JsonAlias("customerId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            BigDecimal units,
            JsonNode metadata
    ) {
    }

    public record AddUsageEventRequest(
            @NotBlank @JsonAlias("customerId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal units,
            JsonNode metadata
    ) {
    }

    public record ResetUsageEventRequest(
            @NotBlank @JsonAlias("customerId") @Size(max = 120) String externalId,
            @NotBlank @Size(max = 80) String billableMetricCode,
            @NotNull Instant timestamp,
            @NotNull @DecimalMin("0.0") BigDecimal resetValue,
            JsonNode metadata
    ) {
    }

    public record UsageEventResponse(
            UUID id,
            UUID customerId,
            UUID membershipId,
            UUID billableMetricId,
            Instant timestamp,
            UsageOperation operation,
            BigDecimal units,
            BigDecimal unitsUsed,
            BigDecimal availableUnits,
            JsonNode metadata,
            Instant createdAt
    ) {

        public static UsageEventResponse from(UsageEvent event) {
            return new UsageEventResponse(
                    event.getId(),
                    event.getCustomerId(),
                    event.getMembershipId(),
                    event.getBillableMetricId(),
                    event.getTimestamp(),
                    event.getOperation(),
                    event.getUnits(),
                    event.getUnitsUsed(),
                    event.getAvailableUnits(),
                    event.getMetadata(),
                    event.getCreatedAt()
            );
        }
    }

    public record UsageCheckResponse(
            String billableMetricCode,
            boolean available,
            BigDecimal requestedUnits,
            BigDecimal availableUnits,
            BigDecimal usedUnits
    ) {
    }
}
