package com.subos.lottery.billablemetric.service.charge;

import java.math.BigDecimal;

public record UsageChargeLine(
        BigDecimal fromUnit,
        BigDecimal toUnit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal total
) {
}
