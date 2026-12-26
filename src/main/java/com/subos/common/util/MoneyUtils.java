package com.subos.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtils {

    public static final int SCALE = 2;
    public static final int USAGE_CHARGE_SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private MoneyUtils() {
    }

    public static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        return value.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal scaleUsageCharge(BigDecimal value) {
        if (value == null) {
            return zeroUsageCharge();
        }
        return value.setScale(USAGE_CHARGE_SCALE, ROUNDING);
    }

    public static BigDecimal scaledOrNull(BigDecimal value) {
        return value == null ? null : scale(value);
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal zeroUsageCharge() {
        return BigDecimal.ZERO.setScale(USAGE_CHARGE_SCALE, ROUNDING);
    }

    public static BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(fieldName + " must be zero or greater.");
        }
        return scale(value);
    }

    public static BigDecimal max(BigDecimal left, BigDecimal right) {
        return left.compareTo(right) >= 0 ? left : right;
    }

    public static String format(BigDecimal value) {
        return scale(value).toPlainString();
    }

    public static String formatUnits(BigDecimal units) {
        return units.stripTrailingZeros().toPlainString();
    }
}
