package com.subos.billablemetric.service.charge;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.common.exception.ValidationException;

@Component
public final class FixedChargeCalculator implements ChargeCalculator {

    public static final String UNLIMITED = "unlimited";

    public static boolean isUnlimited(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            return false;
        }
        if (value.isTextual()) {
            return UNLIMITED.equalsIgnoreCase(value.asText().trim());
        }
        if (value.isObject()) {
            return isUnlimited(value.get("units"));
        }
        return false;
    }

    public static JsonNode unlimitedMeta() {
        return TextNode.valueOf(UNLIMITED);
    }

    @Override
    public ChargeModel model() {
        return ChargeModel.FIXED;
    }

    @Override
    public JsonNode normalizeProperties(JsonNode properties) {
        ObjectNode normalized = JsonNodeFactory.instance.objectNode();
        if (isUnlimited(properties)) {
            normalized.set("units", unlimitedMeta());
            return normalized;
        }
        BigDecimal units = readUnits(properties);
        if (units == null || units.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException(
                    "FIXED charge properties must include a non-negative numeric 'units' value or 'unlimited'."
            );
        }
        normalized.set("units", JsonNodeFactory.instance.numberNode(units));
        return normalized;
    }

    @Override
    public JsonNode initialMeta(JsonNode normalizedProperties) {
        return normalizedProperties.get("units").deepCopy();
    }

    @Override
    public Optional<BigDecimal> initialUsage(BigDecimal previousUsage, boolean resetOnRenewal) {
        if (!resetOnRenewal && previousUsage != null) {
            return Optional.of(previousUsage);
        }
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> availableUnits(JsonNode metaValue, BigDecimal usedUnits) {
        if (isUnlimited(metaValue)) {
            return Optional.empty();
        }
        if (metaValue == null || !metaValue.isNumber()) {
            throw new ValidationException("FIXED metric meta value is not numeric or 'unlimited'.");
        }
        BigDecimal safeUsed = usedUnits == null ? BigDecimal.ZERO : usedUnits;
        return Optional.of(metaValue.decimalValue().subtract(safeUsed));
    }

    @Override
    public BigDecimal calculateCharge(JsonNode metaValue, BigDecimal usedUnits) {
        return BigDecimal.ZERO;
    }

    @Override
    public List<UsageChargeLine> calculateChargeLines(JsonNode metaValue, BigDecimal usedUnits) {
        return List.of();
    }

    private BigDecimal readUnits(JsonNode properties) {
        if (properties == null || properties.isNull()) {
            return null;
        }
        if (properties.isNumber()) {
            return properties.decimalValue();
        }
        if (!properties.isObject()) {
            return null;
        }
        JsonNode unitsNode = properties.get("units");
        if (unitsNode == null || !unitsNode.isNumber()) {
            return null;
        }
        return unitsNode.decimalValue();
    }
}
