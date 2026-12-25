package com.subos.lottery.billablemetric.service.charge;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;

public sealed interface ChargeCalculator
        permits FixedChargeCalculator, BinaryChargeCalculator, VolumeBasedChargeCalculator {

    ChargeModel model();

    /**
     * Validates the user supplied charge properties and returns the canonical representation stored on the charge.
     */
    JsonNode normalizeProperties(JsonNode properties);

    /**
     * Returns the value stored in membership.meta for this charge's billable metric.
     */
    JsonNode initialMeta(JsonNode normalizedProperties);

    /**
     * Returns the initial usage value for the metric, or empty when the metric does not track usage units.
     */
    Optional<BigDecimal> initialUsage(BigDecimal previousUsage, boolean resetOnRenewal);

    /**
     * Returns remaining units for capped metrics, or empty for boolean and unlimited metrics.
     */
    Optional<BigDecimal> availableUnits(JsonNode metaValue, BigDecimal usedUnits);

    /**
     * Calculates the accumulated usage charge for volume-based metrics.
     */
    BigDecimal calculateCharge(JsonNode metaValue, BigDecimal usedUnits);

    /**
     * Produces per-tier breakdown lines for invoice generation.
     */
    List<UsageChargeLine> calculateChargeLines(JsonNode metaValue, BigDecimal usedUnits);
}
