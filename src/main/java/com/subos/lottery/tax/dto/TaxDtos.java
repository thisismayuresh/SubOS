package com.subos.lottery.tax.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.subos.lottery.tax.entity.TaxRate;

public final class TaxDtos {

    private TaxDtos() {
    }

    public record UpsertTaxRateRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency,
            @NotBlank @Size(max = 120) String label,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal percentage
    ) {
    }

    public record TaxRateResponse(
            UUID id,
            String currency,
            String label,
            BigDecimal percentage,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static TaxRateResponse from(TaxRate rate) {
            return new TaxRateResponse(
                    rate.getId(),
                    rate.getCurrency(),
                    rate.getLabel(),
                    rate.getPercentage(),
                    rate.getCreatedAt(),
                    rate.getUpdatedAt()
            );
        }
    }

    public record TaxCalculation(String label, BigDecimal percentage, BigDecimal amount) {
    }
}
