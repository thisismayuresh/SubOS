package com.subos.lottery.billablemetric.service.charge;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;

@Component
public final class VolumeBasedChargeCalculator implements ChargeCalculator {

    @Override
    public ChargeModel model() {
        return ChargeModel.VOLUME_BASED;
    }

    @Override
    public JsonNode normalizeProperties(JsonNode properties) {
        List<VolumeTier> tiers = parseTiers(properties);
        ObjectNode normalized = JsonNodeFactory.instance.objectNode();
        ArrayNode tierArray = normalized.putArray("tiers");
        for (VolumeTier tier : tiers) {
            ObjectNode tierNode = tierArray.addObject();
            tierNode.set("firstUnit", JsonNodeFactory.instance.numberNode(tier.firstUnit()));
            if (tier.lastUnit() == null) {
                tierNode.putNull("lastUnit");
            } else {
                tierNode.set("lastUnit", JsonNodeFactory.instance.numberNode(tier.lastUnit()));
            }
            tierNode.set("perUnit", JsonNodeFactory.instance.numberNode(tier.perUnit()));
        }
        return normalized;
    }

    @Override
    public JsonNode initialMeta(JsonNode normalizedProperties) {
        return normalizedProperties.get("tiers").deepCopy();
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
        return Optional.empty();
    }

    @Override
    public BigDecimal calculateCharge(JsonNode metaValue, BigDecimal usedUnits) {
        List<UsageChargeLine> lines = calculateChargeLines(metaValue, usedUnits);
        BigDecimal total = BigDecimal.ZERO;
        for (UsageChargeLine line : lines) {
            total = total.add(line.total());
        }
        return MoneyUtils.scale(total);
    }

    @Override
    public List<UsageChargeLine> calculateChargeLines(JsonNode metaValue, BigDecimal usedUnits) {
        List<VolumeTier> tiers = parseTiers(metaValue);
        BigDecimal safeUsedUnits = usedUnits == null || usedUnits.compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO
                : usedUnits;
        List<UsageChargeLine> lines = new ArrayList<>();
        if (safeUsedUnits.compareTo(BigDecimal.ZERO) == 0) {
            return lines;
        }

        for (VolumeTier tier : tiers) {
            if (safeUsedUnits.compareTo(tier.firstUnit()) < 0) {
                break;
            }
            BigDecimal tierUpperBound = tier.lastUnit() == null ? safeUsedUnits : tier.lastUnit();
            BigDecimal effectiveUpperBound = safeUsedUnits.min(tierUpperBound);
            if (effectiveUpperBound.compareTo(tier.firstUnit()) < 0) {
                continue;
            }
            BigDecimal quantity = effectiveUpperBound
                    .subtract(tier.firstUnit())
                    .add(BigDecimal.ONE);
            String unitPriceText = tier.perUnit().stripTrailingZeros().toPlainString();
            BigDecimal unitPrice = new BigDecimal(unitPriceText);
            BigDecimal total = MoneyUtils.scale(quantity.multiply(tier.perUnit()));
            lines.add(new UsageChargeLine(
                    tier.firstUnit(),
                    effectiveUpperBound,
                    quantity,
                    unitPrice,
                    total
            ));
        }

        return lines;
    }

    private List<VolumeTier> parseTiers(JsonNode properties) {
        JsonNode tiersNode = properties;
        if (properties != null && properties.isObject()) {
            tiersNode = properties.get("tiers");
        }
        if (tiersNode == null || !tiersNode.isArray() || tiersNode.isEmpty()) {
            throw new ValidationException("VOLUME_BASED charge requires a non-empty 'tiers' array.");
        }

        List<VolumeTier> tiers = new ArrayList<>();
        for (JsonNode tierNode : tiersNode) {
            if (tierNode == null || !tierNode.isObject()) {
                throw new ValidationException("Each VOLUME_BASED tier must be an object.");
            }
            BigDecimal firstUnit = readRequiredDecimal(tierNode, "firstUnit", "first_unit");
            BigDecimal lastUnit = readOptionalDecimal(tierNode, "lastUnit", "last_unit");
            BigDecimal perUnit = readRequiredDecimal(tierNode, "perUnit", "per_unit");

            if (firstUnit.compareTo(BigDecimal.ONE) < 0) {
                throw new ValidationException("Tier firstUnit must be at least 1.");
            }
            if (lastUnit != null && lastUnit.compareTo(firstUnit) < 0) {
                throw new ValidationException("Tier lastUnit must be greater than or equal to firstUnit.");
            }
            if (perUnit.compareTo(BigDecimal.ZERO) < 0) {
                throw new ValidationException("Tier perUnit must be zero or greater.");
            }
            tiers.add(new VolumeTier(firstUnit, lastUnit, perUnit));
        }

        tiers.sort(Comparator.comparing(VolumeTier::firstUnit));
        validateContiguousTiers(tiers);
        return tiers;
    }

    private void validateContiguousTiers(List<VolumeTier> tiers) {
        VolumeTier firstTier = tiers.getFirst();
        if (firstTier.firstUnit().compareTo(BigDecimal.ONE) != 0) {
            throw new ValidationException("The first VOLUME_BASED tier must start at firstUnit 1.");
        }
        for (int index = 1; index < tiers.size(); index++) {
            VolumeTier previous = tiers.get(index - 1);
            VolumeTier current = tiers.get(index);
            if (previous.lastUnit() == null) {
                throw new ValidationException("No tier may follow a tier with an unbounded lastUnit.");
            }
            BigDecimal expectedFirstUnit = previous.lastUnit().add(BigDecimal.ONE);
            if (current.firstUnit().compareTo(expectedFirstUnit) != 0) {
                throw new ValidationException("VOLUME_BASED tiers must be contiguous and sorted by firstUnit.");
            }
        }
    }

    private BigDecimal readRequiredDecimal(JsonNode node, String camelField, String snakeField) {
        JsonNode valueNode = findField(node, camelField, snakeField);
        if (valueNode == null || !valueNode.isNumber()) {
            throw new ValidationException("Tier field '" + camelField + "' must be numeric.");
        }
        return valueNode.decimalValue();
    }

    private BigDecimal readOptionalDecimal(JsonNode node, String camelField, String snakeField) {
        JsonNode valueNode = findField(node, camelField, snakeField);
        if (valueNode == null || valueNode.isNull() || valueNode.isMissingNode()) {
            return null;
        }
        if (valueNode.isNumber()) {
            return valueNode.decimalValue();
        }
        if (valueNode.isTextual()) {
            String text = valueNode.asText().trim();
            if (text.isEmpty() || "∞".equals(text)) {
                return null;
            }
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException exception) {
                throw new ValidationException("Tier field '" + camelField + "' must be numeric, null or '∞'.");
            }
        }
        throw new ValidationException("Tier field '" + camelField + "' must be numeric, null or '∞'.");
    }

    private JsonNode findField(JsonNode node, String camelField, String snakeField) {
        JsonNode valueNode = node.get(camelField);
        if (valueNode != null) {
            return valueNode;
        }
        return node.get(snakeField);
    }

    private record VolumeTier(BigDecimal firstUnit, BigDecimal lastUnit, BigDecimal perUnit) {
    }
}
