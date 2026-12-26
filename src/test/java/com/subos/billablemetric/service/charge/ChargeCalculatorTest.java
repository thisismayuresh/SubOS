package com.subos.billablemetric.service.charge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.common.exception.ValidationException;

class ChargeCalculatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final FixedChargeCalculator fixedCalculator = new FixedChargeCalculator();
    private final BinaryChargeCalculator binaryCalculator = new BinaryChargeCalculator();
    private final VolumeBasedChargeCalculator volumeCalculator = new VolumeBasedChargeCalculator();

    @Test
    void fixedChargeNormalizesNumericAndObjectUnits() throws Exception {
        assertEquals(100, fixedCalculator.normalizeProperties(objectMapper.readTree("100")).get("units").intValue());
        JsonNode normalized = fixedCalculator.normalizeProperties(objectMapper.readTree("{\"units\":250.5}"));
        assertEquals(new BigDecimal("250.5"), normalized.get("units").decimalValue());
        assertEquals(new BigDecimal("150.5"),
                fixedCalculator.availableUnits(normalized.get("units"), new BigDecimal("100")).orElseThrow());
    }

    @Test
    void fixedChargeSupportsUnlimitedUnits() throws Exception {
        JsonNode normalized = fixedCalculator.normalizeProperties(
                objectMapper.readTree("{\"units\":\"UNLIMITED\"}"));
        assertEquals("unlimited", normalized.get("units").asText());
        assertEquals("unlimited", fixedCalculator.initialMeta(normalized).asText());
        assertTrue(fixedCalculator.availableUnits(normalized.get("units"), new BigDecimal("100")).isEmpty());
        assertEquals("unlimited",
                fixedCalculator.normalizeProperties(objectMapper.readTree("\"unlimited\"")).get("units").asText());
        assertThrows(ValidationException.class,
                () -> fixedCalculator.normalizeProperties(objectMapper.readTree("{\"units\":\"forever\"}")));
    }

    @Test
    void fixedChargeRejectsNegativeOrMissingUnits() throws Exception {
        assertThrows(ValidationException.class,
                () -> fixedCalculator.normalizeProperties(objectMapper.readTree("{\"units\":-1}")));
        assertThrows(ValidationException.class,
                () -> fixedCalculator.normalizeProperties(objectMapper.readTree("{}")));
    }

    @Test
    void binaryChargeNormalizesAndReadsAvailability() throws Exception {
        JsonNode normalized = binaryCalculator.normalizeProperties(objectMapper.readTree("{\"available\":true}"));
        assertTrue(binaryCalculator.isAvailable(normalized.get("available")));
        assertFalse(binaryCalculator.isAvailable(binaryCalculator.normalizeProperties(
                objectMapper.readTree("{\"available\":false}")).get("available")));
        assertThrows(ValidationException.class,
                () -> binaryCalculator.normalizeProperties(objectMapper.readTree("{\"available\":\"yes\"}")));
    }

    @Test
    void volumeChargeCalculatesGraduatedTiers() throws Exception {
        JsonNode tiers = objectMapper.readTree("""
                [
                  {"firstUnit":1,"lastUnit":10,"perUnit":2},
                  {"first_unit":11,"last_unit":20,"per_unit":1.5},
                  {"firstUnit":21,"lastUnit":null,"perUnit":0.25}
                ]
                """);
        JsonNode normalized = volumeCalculator.normalizeProperties(tiers);
        JsonNode meta = volumeCalculator.initialMeta(normalized);

        assertEquals(new BigDecimal("0.00"),
                volumeCalculator.calculateCharge(meta, BigDecimal.ZERO));
        assertEquals(new BigDecimal("20.00"),
                volumeCalculator.calculateCharge(meta, new BigDecimal("10")));
        assertEquals(new BigDecimal("35.00"),
                volumeCalculator.calculateCharge(meta, new BigDecimal("20")));
        assertEquals(new BigDecimal("40.00"),
                volumeCalculator.calculateCharge(meta, new BigDecimal("40")));

        List<UsageChargeLine> lines = volumeCalculator.calculateChargeLines(meta, new BigDecimal("15"));
        assertEquals(2, lines.size());
        assertEquals(new BigDecimal("20.00"), lines.getFirst().total());
        assertEquals(new BigDecimal("7.50"), lines.getLast().total());
    }

    @Test
    void volumeChargeRejectsNonContiguousTiers() throws Exception {
        JsonNode tiers = objectMapper.readTree("""
                [
                  {"firstUnit":1,"lastUnit":10,"perUnit":2},
                  {"firstUnit":12,"lastUnit":null,"perUnit":1}
                ]
                """);
        assertThrows(ValidationException.class, () -> volumeCalculator.normalizeProperties(tiers));
    }

    @Test
    void volumeChargeKeepsUsageAcrossRenewalRules() {
        assertEquals(new BigDecimal("7"),
                volumeCalculator.initialUsage(new BigDecimal("7"), false).orElseThrow());
        assertEquals(BigDecimal.ZERO,
                volumeCalculator.initialUsage(new BigDecimal("7"), true).orElseThrow());
        assertEquals(BigDecimal.ZERO,
                fixedCalculator.initialUsage(new BigDecimal("7"), true).orElseThrow());
        assertEquals(new BigDecimal("7"),
                fixedCalculator.initialUsage(new BigDecimal("7"), false).orElseThrow());
    }

    @Test
    void volumeChargeHandlesUnboundedTierWithInfinityText() throws Exception {
        JsonNode tiers = JsonNodeFactory.instance.arrayNode()
                .add(JsonNodeFactory.instance.objectNode()
                        .put("firstUnit", 1)
                        .put("perUnit", 3));
        JsonNode normalized = volumeCalculator.normalizeProperties(tiers);
        assertEquals(new BigDecimal("9.00"),
                volumeCalculator.calculateCharge(normalized.get("tiers"), new BigDecimal("3")));
    }
}
