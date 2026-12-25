package com.subos.lottery.membership.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.plans.enums.PaymentMode;
import com.subos.lottery.plans.enums.PlanInterval;
import com.subos.lottery.plans.enums.PlanKind;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public final class MembershipDtos {

    private MembershipDtos() {
    }

    public record ChargeSummary(
            UUID chargeId,
            String metricCode,
            String metricName,
            ChargeModel chargeModel,
            JsonNode properties,
            BigDecimal gracePercentage
    ) {
    }

    public record MembershipResponse(
            UUID id,
            UUID projectId,
            UUID customerId,
            String customerExternalId,
            UUID planId,
            String planCode,
            String planName,
            PlanKind planKind,
            PaymentMode paymentMode,
            PlanInterval interval,
            int intervalCount,
            Integer trialDays,
            int dueDays,
            int entriesPerPurchase,
            BigDecimal planFixedCost,
            String planCurrency,
            List<ChargeSummary> charges,
            LocalDate membershipDate,
            LocalDate expiryDate,
            LocalDate canceledOn,
            boolean active,
            int sortOrder,
            BigDecimal charge,
            JsonNode meta,
            JsonNode usage,
            String invoiceId,
            String currency,
            int ticketEntries,
            LocalDate gracePeriodEndDate,
            long remainingGraceDays,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CustomerMetricsResponse(
            String planName,
            String planCode,
            BigDecimal charge,
            Map<String, Object> meta
    ) {
    }

    public record BulkCancelRequest(
            @NotEmpty @Size(max = 500) List<@NotBlank String> externalIds
    ) {
    }

    public record BulkCancelItem(String externalId, boolean success, String message) {
    }
}
