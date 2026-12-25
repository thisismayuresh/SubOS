package com.subos.lottery.billablemetric.service.charge;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.common.exception.ValidationException;

@Component
public final class BinaryChargeCalculator implements ChargeCalculator {

    @Override
    public ChargeModel model() {
        return ChargeModel.BINARY;
    }

    @Override
    public JsonNode normalizeProperties(JsonNode properties) {
        Boolean available = readAvailable(properties);
        if (available == null) {
            throw new ValidationException("BINARY charge properties must include a boolean 'available' value.");
        }
        ObjectNode normalized = JsonNodeFactory.instance.objectNode();
        normalized.set("available", BooleanNode.valueOf(available));
        return normalized;
    }

    @Override
    public JsonNode initialMeta(JsonNode normalizedProperties) {
        return normalizedProperties.get("available").deepCopy();
    }

    @Override
    public Optional<BigDecimal> initialUsage(BigDecimal previousUsage, boolean resetOnRenewal) {
        return Optional.empty();
    }

    @Override
    public Optional<BigDecimal> availableUnits(JsonNode metaValue, BigDecimal usedUnits) {
        return Optional.empty();
    }

    @Override
    public BigDecimal calculateCharge(JsonNode metaValue, BigDecimal usedUnits) {
        return BigDecimal.ZERO;
    }

    @Override
    public List<UsageChargeLine> calculateChargeLines(JsonNode metaValue, BigDecimal usedUnits) {
        return List.of();
    }

    public boolean isAvailable(JsonNode metaValue) {
        if (metaValue == null || !metaValue.isBoolean()) {
            throw new ValidationException("BINARY metric meta value is not boolean.");
        }
        return metaValue.booleanValue();
    }

    private Boolean readAvailable(JsonNode properties) {
        if (properties == null || properties.isNull()) {
            return null;
        }
        if (properties.isBoolean()) {
            return properties.booleanValue();
        }
        if (!properties.isObject()) {
            return null;
        }
        JsonNode availableNode = properties.get("available");
        if (availableNode == null || !availableNode.isBoolean()) {
            return null;
        }
        return availableNode.booleanValue();
    }
}
