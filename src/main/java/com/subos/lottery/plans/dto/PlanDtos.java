package com.subos.lottery.plans.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.subos.lottery.plans.entity.Charge;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.plans.enums.PaymentMode;
import com.subos.lottery.plans.enums.PlanInterval;
import com.subos.lottery.plans.enums.PlanKind;

public final class PlanDtos {

    private PlanDtos() {
    }

    public record ChargeRequest(
            @NotNull UUID billableMetricId,
            @NotNull ChargeModel chargeModel,
            @NotNull JsonNode properties,
            @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal gracePercentage
    ) {
    }

    public record CreatePlanRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotNull @DecimalMin("0.0") BigDecimal fixedCost,
            @NotNull PaymentMode paymentMode,
            PlanInterval interval,
            @Min(0) Integer trialDays,
            @Min(0) Integer dueDays,
            @Size(max = 512) String successRedirectUrl,
            Boolean isDefault,
            @Min(1) Integer intervalCount,
            PlanKind planKind,
            @Min(0) Integer entriesPerPurchase,
            JsonNode meta,
            @NotNull @Valid List<@Valid ChargeRequest> charges
    ) {
    }

    public record UpdatePlanRequest(
            @Size(max = 120) String name,
            @Size(max = 80) String code,
            @Size(min = 3, max = 3) String currency,
            @DecimalMin("0.0") BigDecimal fixedCost,
            PaymentMode paymentMode,
            PlanInterval interval,
            @Min(0) Integer trialDays,
            @Min(0) Integer dueDays,
            @Size(max = 512) String successRedirectUrl,
            Boolean isDefault,
            @Min(1) Integer intervalCount,
            @Min(0) Integer sortOrder,
            PlanKind planKind,
            @Min(0) Integer entriesPerPurchase,
            JsonNode meta,
            @Valid List<@Valid ChargeRequest> updateCharges,
            List<UUID> removeBillableMetricIds
    ) {
    }

    public record ChargeResponse(
            UUID id,
            UUID billableMetricId,
            String billableMetricCode,
            String billableMetricName,
            ChargeModel chargeModel,
            JsonNode properties,
            BigDecimal gracePercentage
    ) {

        public static ChargeResponse from(Charge charge) {
            return new ChargeResponse(
                    charge.getId(),
                    charge.getBillableMetric().getId(),
                    charge.getBillableMetric().getCode(),
                    charge.getBillableMetric().getName(),
                    charge.getChargeModel(),
                    charge.getProperties(),
                    charge.getGracePercentage()
            );
        }
    }

    public record PlanResponse(
            UUID id,
            String name,
            String code,
            String currency,
            BigDecimal fixedCost,
            PaymentMode paymentMode,
            PlanInterval interval,
            int intervalCount,
            Integer trialDays,
            int dueDays,
            String successRedirectUrl,
            boolean isDefault,
            int sortOrder,
            PlanKind planKind,
            int entriesPerPurchase,
            JsonNode meta,
            List<ChargeResponse> charges,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static PlanResponse from(Plan plan) {
            List<ChargeResponse> chargeResponses = plan.getCharges()
                    .stream()
                    .map(ChargeResponse::from)
                    .toList();

            return new PlanResponse(
                    plan.getId(),
                    plan.getName(),
                    plan.getCode(),
                    plan.getCurrency(),
                    plan.getFixedCost(),
                    plan.getPaymentMode(),
                    plan.getInterval(),
                    plan.getIntervalCount(),
                    plan.getTrialDays(),
                    plan.getDueDays(),
                    plan.getSuccessRedirectUrl(),
                    plan.isDefault(),
                    plan.getSortOrder(),
                    plan.getPlanKind(),
                    plan.getEntriesPerPurchase(),
                    plan.getMeta(),
                    chargeResponses,
                    plan.getCreatedAt(),
                    plan.getUpdatedAt()
            );
        }
    }
}
