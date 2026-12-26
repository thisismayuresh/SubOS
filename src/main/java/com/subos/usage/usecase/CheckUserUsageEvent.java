package com.subos.usage.usecase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.billablemetric.service.charge.ChargeCalculator;
import com.subos.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.billablemetric.service.charge.FixedChargeCalculator;
import com.subos.common.exception.ValidationException;
import com.subos.common.util.MoneyUtils;
import com.subos.user.repository.UserRepository;
import com.subos.entity.User;
import com.subos.entity.Membership;
import com.subos.membership.service.MembershipService;
import com.subos.membership.service.MembershipService.ActiveMetricContext;
import com.subos.usage.dto.UsageDtos.UsageCheckResponse;

@Service
public class CheckUserUsageEvent {

    private final UserRepository userRepository;
    private final MembershipService membershipService;
    private final ChargeCalculatorRegistry calculatorRegistry;

    public CheckUserUsageEvent(
            UserRepository userRepository,
            MembershipService membershipService,
            ChargeCalculatorRegistry calculatorRegistry
    ) {
        this.userRepository = userRepository;
        this.membershipService = membershipService;
        this.calculatorRegistry = calculatorRegistry;
    }

    @Transactional(readOnly = true)
    public UsageCheckResponse execute(
            UUID projectId,
            String externalId,
            String billableMetricCode,
            BigDecimal requestedUnits
    ) {
        if (!StringUtils.hasText(externalId)) {
            throw new ValidationException("externalId is required.");
        }
        if (!StringUtils.hasText(billableMetricCode)) {
            throw new ValidationException("billableMetricCode is required.");
        }
        billableMetricCode = billableMetricCode.trim().toUpperCase(Locale.ROOT);

        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                user.getId(),
                billableMetricCode
        );
        Membership membership = context.membership();
        ChargeModel chargeModel = context.charge().getChargeModel();
        BigDecimal requested = MoneyUtils.scaledOrNull(requestedUnits);
        JsonNode usedNode = null;
        if (membership.getUsage() != null && membership.getUsage().isObject()) {
            usedNode = membership.getUsage().get(billableMetricCode);
        }
        BigDecimal usedUnits = MoneyUtils.zero();
        if (usedNode != null && usedNode.isNumber()) {
            usedUnits = MoneyUtils.scale(usedNode.decimalValue());
        }
        JsonNode metaValue = null;
        if (membership.getMeta() != null) {
            metaValue = membership.getMeta().get(billableMetricCode);
        }

        switch (chargeModel) {
            case BINARY -> {
                boolean available = metaValue != null
                        && metaValue.isBoolean()
                        && metaValue.booleanValue();
                return new UsageCheckResponse(
                        billableMetricCode,
                        available,
                        requested,
                        null,
                        null,
                        MoneyUtils.zeroUsageCharge()
                );
            }
            case FIXED -> {
                if (FixedChargeCalculator.isUnlimited(metaValue)) {
                    boolean available = requested == null || requested.signum() >= 0;
                    return new UsageCheckResponse(
                            billableMetricCode,
                            available,
                            requested,
                            FixedChargeCalculator.UNLIMITED,
                            usedUnits,
                            MoneyUtils.zeroUsageCharge()
                    );
                }
                if (metaValue == null || !metaValue.isNumber()) {
                    throw new ValidationException("FIXED metric meta value is not numeric or 'unlimited'.");
                }
                BigDecimal allocated = metaValue.decimalValue();
                BigDecimal gracePercentage = context.charge().getGracePercentage();
                BigDecimal graceUnits = BigDecimal.ZERO;
                if (allocated.signum() > 0 && gracePercentage.signum() > 0) {
                    graceUnits = allocated.multiply(gracePercentage)
                            .divide(BigDecimal.valueOf(100), 0, RoundingMode.CEILING);
                }
                BigDecimal totalAllowed = allocated.add(graceUnits);
                BigDecimal remainingWithGrace = totalAllowed.subtract(usedUnits);
                boolean available;
                if (remainingWithGrace.signum() <= 0) {
                    available = false;
                } else if (requested == null) {
                    available = true;
                } else {
                    available = requested.signum() >= 0
                            && requested.compareTo(remainingWithGrace) <= 0;
                }
                BigDecimal rawRemaining = allocated.subtract(usedUnits);
                Object availableUnits;
                if (rawRemaining.signum() > 0) {
                    availableUnits = MoneyUtils.scale(rawRemaining);
                } else {
                    BigDecimal graceRemaining = totalAllowed.subtract(usedUnits);
                    if (graceRemaining.signum() > 0) {
                        availableUnits = MoneyUtils.scale(graceRemaining);
                    } else {
                        availableUnits = MoneyUtils.zero();
                    }
                }
                return new UsageCheckResponse(
                        billableMetricCode,
                        available,
                        requested,
                        availableUnits,
                        usedUnits,
                        MoneyUtils.zeroUsageCharge()
                );
            }
            case VOLUME_BASED -> {
                boolean available = requested == null || requested.signum() >= 0;
                ChargeCalculator calculator = calculatorRegistry.require(ChargeModel.VOLUME_BASED);
                BigDecimal charge = MoneyUtils.scaleUsageCharge(
                        calculator.calculateCharge(metaValue, usedUnits)
                );
                return new UsageCheckResponse(
                        billableMetricCode,
                        available,
                        requested,
                        null,
                        usedUnits,
                        charge
                );
            }
            default -> throw new ValidationException("Unsupported charge model: " + chargeModel);
        }
    }
}
