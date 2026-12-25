package com.subos.lottery.coupon.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.subos.lottery.coupon.enums.CouponType;

public final class CouponDtos {

    private CouponDtos() {
    }

    public record CreateCouponRequest(
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(max = 120) String name,
            @NotNull CouponType type,
            @NotNull @DecimalMin("0.0") BigDecimal unit,
            @Min(1) Integer maxRedemptions,
            @NotNull Instant startDate,
            @NotNull Instant expiryDate,
            @NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency
    ) {
    }

    public record UpdateCouponRequest(
            @Size(max = 80) String code,
            @Size(max = 120) String name,
            CouponType type,
            @DecimalMin("0.0") BigDecimal unit,
            @Min(1) Integer maxRedemptions,
            Instant startDate,
            Instant expiryDate,
            @Pattern(regexp = "[A-Za-z]{3}") String currency
    ) {
    }

    public record CouponStatusRequest(@NotNull Boolean active) {
    }

    public record CouponResponse(
            UUID id,
            String code,
            String name,
            CouponType type,
            BigDecimal unit,
            Integer maxRedemptions,
            long redemptionCount,
            Instant startDate,
            Instant expiryDate,
            String currency,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CouponValidationResponse(
            UUID couponId,
            String code,
            CouponType type,
            BigDecimal discountAmount,
            BigDecimal finalAmount,
            String currency
    ) {
    }
}
