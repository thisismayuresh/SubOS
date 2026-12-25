package com.subos.lottery.usage.usecase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.entity.Customer;
import com.subos.lottery.entity.Membership;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.MembershipService.ActiveMetricContext;
import com.subos.lottery.usage.dto.UsageDtos.UsageCheckResponse;

@Service
public class CheckUserUsageEvent {

    private final CustomerRepository customerRepository;
    private final MembershipService membershipService;

    public CheckUserUsageEvent(CustomerRepository customerRepository, MembershipService membershipService) {
        this.customerRepository = customerRepository;
        this.membershipService = membershipService;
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

        Customer customer = customerRepository.getByProjectIdAndExternalId(projectId, externalId);
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                billableMetricCode
        );
        Membership membership = context.membership();
        ChargeModel chargeModel = context.charge().getChargeModel();
        BigDecimal requested = MoneyUtils.scaledOrNull(requestedUnits);
        JsonNode usedNode = membership.getUsage() != null && membership.getUsage().isObject()
                ? membership.getUsage().get(billableMetricCode)
                : null;
        BigDecimal usedUnits = usedNode != null && usedNode.isNumber()
                ? MoneyUtils.scale(usedNode.decimalValue())
                : MoneyUtils.zero();
        JsonNode metaValue = membership.getMeta() == null
                ? null
                : membership.getMeta().get(billableMetricCode);

        switch (chargeModel) {
            case BINARY -> {
                boolean available = metaValue != null
                        && metaValue.isBoolean()
                        && metaValue.booleanValue();
                return new UsageCheckResponse(billableMetricCode, available, requested, null, null);
            }
            case FIXED -> {
                if (metaValue == null || !metaValue.isNumber()) {
                    throw new ValidationException("FIXED metric meta value is not numeric.");
                }
                BigDecimal allocated = metaValue.decimalValue();
                BigDecimal gracePercentage = context.charge().getGracePercentage();
                BigDecimal graceUnits = MoneyUtils.isPositive(allocated) && MoneyUtils.isPositive(gracePercentage)
                        ? allocated.multiply(gracePercentage).divide(BigDecimal.valueOf(100), 0, RoundingMode.CEILING)
                        : BigDecimal.ZERO;
                BigDecimal totalAllowed = allocated.add(graceUnits);
                BigDecimal remainingWithGrace = totalAllowed.subtract(usedUnits);
                boolean available;
                if (!MoneyUtils.isPositive(remainingWithGrace)) {
                    available = false;
                } else if (requested == null) {
                    available = true;
                } else {
                    available = MoneyUtils.isNonNegative(requested)
                            && !MoneyUtils.exceeds(requested, remainingWithGrace);
                }
                BigDecimal rawRemaining = allocated.subtract(usedUnits);
                BigDecimal availableUnits;
                if (MoneyUtils.isPositive(rawRemaining)) {
                    availableUnits = MoneyUtils.scale(rawRemaining);
                } else {
                    BigDecimal graceRemaining = totalAllowed.subtract(usedUnits);
                    if (MoneyUtils.isPositive(graceRemaining)) {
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
                        usedUnits
                );
            }
            case VOLUME_BASED -> {
                boolean available = requested == null || MoneyUtils.isNonNegative(requested);
                return new UsageCheckResponse(billableMetricCode, available, requested, null, usedUnits);
            }
            default -> throw new ValidationException("Unsupported charge model: " + chargeModel);
        }
    }
}
