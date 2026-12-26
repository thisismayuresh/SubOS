package com.subos.usage.usecase;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.billablemetric.service.charge.ChargeCalculator;
import com.subos.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.billablemetric.service.charge.FixedChargeCalculator;
import com.subos.common.exception.QuotaExceededException;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.common.exception.ValidationException;
import com.subos.common.util.MoneyUtils;
import com.subos.user.repository.UserRepository;
import com.subos.entity.User;
import com.subos.entity.Membership;
import com.subos.entity.UsageEvent;
import com.subos.membership.repository.MembershipRepository;
import com.subos.membership.service.MembershipService;
import com.subos.membership.service.MembershipService.ActiveMetricContext;
import com.subos.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.usage.enums.UsageOperation;
import com.subos.usage.repository.UsageEventRepository;
import com.subos.webhook.enums.WebhookEventType;
import com.subos.webhook.service.WebhookService;

@Service
public class CreateUsageEvent {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int[] QUOTA_THRESHOLDS = {90, 95, 100};

    private final UsageEventRepository usageEventRepository;
    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final WebhookService webhookService;

    public CreateUsageEvent(
            UsageEventRepository usageEventRepository,
            UserRepository userRepository,
            MembershipRepository membershipRepository,
            MembershipService membershipService,
            ChargeCalculatorRegistry calculatorRegistry,
            WebhookService webhookService
    ) {
        this.usageEventRepository = usageEventRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.membershipService = membershipService;
        this.calculatorRegistry = calculatorRegistry;
        this.webhookService = webhookService;
    }

    @Transactional
    public UsageEventResponse execute(UUID projectId, CreateUsageEventRequest request) {
        String externalId = request.externalId();
        String metricCode = request.billableMetricCode();
        Instant timestamp = request.timestamp();
        JsonNode rawMetadata = request.metadata();

        if (!StringUtils.hasText(externalId)) {
            throw new ValidationException("externalId is required.");
        }
        if (!StringUtils.hasText(metricCode)) {
            throw new ValidationException("billableMetricCode is required.");
        }
        if (timestamp == null) {
            throw new ValidationException("timestamp is required.");
        }
        metricCode = metricCode.trim().toUpperCase(Locale.ROOT);

        BigDecimal rawUnits = request.units();
        if (rawUnits == null) {
            JsonNode unitsNode = null;
            if (rawMetadata != null && rawMetadata.isObject()) {
                unitsNode = rawMetadata.get("units");
            }
            if (unitsNode == null || unitsNode.isNull()) {
                throw new ValidationException("units is required (top-level units or metadata.units).");
            }
            if (unitsNode.isNumber()) {
                rawUnits = unitsNode.decimalValue();
            } else if (unitsNode.isTextual()) {
                try {
                    rawUnits = new BigDecimal(unitsNode.asText().trim());
                } catch (NumberFormatException exception) {
                    throw new ValidationException("units must be numeric.");
                }
            } else {
                throw new ValidationException("units must be numeric.");
            }
        }
        if (rawUnits.signum() < 0) {
            throw new ValidationException("Usage units cannot be negative.");
        }
        BigDecimal eventUnits = MoneyUtils.scale(rawUnits);

        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        if (rawMetadata != null && !rawMetadata.isNull() && !rawMetadata.isMissingNode()) {
            if (!rawMetadata.isObject()) {
                throw new ValidationException("metadata must be a JSON object.");
            }
            metadata.setAll((ObjectNode) rawMetadata.deepCopy());
        }
        metadata.put("operation", UsageOperation.CONSUME.name().toLowerCase(Locale.ROOT));
        metadata.set("units", JsonNodeFactory.instance.numberNode(eventUnits));

        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, user.getId());
        if (activeMemberships.isEmpty()) {
            throw new ResourceNotFoundException("No active membership found for user: " + externalId);
        }
        Membership membership = activeMemberships.getFirst();
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                user.getId(),
                metricCode
        );

        ObjectNode metaNode = JsonNodeFactory.instance.objectNode();
        if (membership.getMeta() != null && membership.getMeta().isObject()) {
            metaNode = (ObjectNode) membership.getMeta().deepCopy();
        }
        ObjectNode usageNode = JsonNodeFactory.instance.objectNode();
        if (membership.getUsage() != null && membership.getUsage().isObject()) {
            usageNode = (ObjectNode) membership.getUsage().deepCopy();
        }
        JsonNode usedNode = usageNode.get(metricCode);
        BigDecimal usedBefore = MoneyUtils.zero();
        if (usedNode != null && usedNode.isNumber()) {
            usedBefore = MoneyUtils.scale(usedNode.decimalValue());
        }

        ChargeModel chargeModel = context.charge().getChargeModel();
        BigDecimal usedAfter = usedBefore;
        Object availableUnits = null;
        BigDecimal allocatedUnits = null;
        BigDecimal charge = MoneyUtils.zeroUsageCharge();

        switch (chargeModel) {
            case FIXED -> {
                JsonNode allocatedNode = metaNode.get(metricCode);
                if (FixedChargeCalculator.isUnlimited(allocatedNode)) {
                    usedAfter = usedBefore.add(eventUnits);
                    usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(usedAfter));
                    availableUnits = FixedChargeCalculator.UNLIMITED;
                } else {
                    if (allocatedNode == null || !allocatedNode.isNumber()) {
                        throw new ValidationException("FIXED metric meta value is not numeric or 'unlimited'.");
                    }
                    BigDecimal allocated = allocatedNode.decimalValue();
                    BigDecimal gracePercentage = context.charge().getGracePercentage();
                    BigDecimal graceUnits = BigDecimal.ZERO;
                    if (allocated.signum() > 0 && gracePercentage.signum() > 0) {
                        graceUnits = allocated.multiply(gracePercentage).divide(HUNDRED, 0, RoundingMode.CEILING);
                    }
                    BigDecimal totalAllowed = allocated.add(graceUnits);
                    BigDecimal remainingWithGrace = totalAllowed.subtract(usedBefore);
                    if (eventUnits.signum() > 0) {
                        if (remainingWithGrace.signum() <= 0) {
                            throw new QuotaExceededException(
                                    "Usage quota is exhausted for this metric. Available units including grace: 0."
                            );
                        }
                        if (eventUnits.compareTo(remainingWithGrace) > 0) {
                            throw new QuotaExceededException(
                                    "Cannot use " + MoneyUtils.formatUnits(eventUnits)
                                            + " units. Available units including grace: "
                                            + MoneyUtils.formatUnits(remainingWithGrace)
                            );
                        }
                    }
                    usedAfter = usedBefore.add(eventUnits);
                    usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(usedAfter));
                    BigDecimal rawRemaining = allocated.subtract(usedAfter);
                    BigDecimal graceRemaining = totalAllowed.subtract(usedAfter);
                    if (rawRemaining.signum() > 0) {
                        availableUnits = MoneyUtils.scale(rawRemaining);
                    } else if (graceRemaining.signum() > 0) {
                        availableUnits = MoneyUtils.scale(graceRemaining);
                    } else {
                        availableUnits = MoneyUtils.zero();
                    }
                    allocatedUnits = allocated;
                }
            }
            case VOLUME_BASED -> {
                usedAfter = usedBefore.add(eventUnits);
                usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(usedAfter));
                ChargeCalculator calculator = calculatorRegistry.require(ChargeModel.VOLUME_BASED);
                charge = MoneyUtils.scaleUsageCharge(
                        calculator.calculateCharge(metaNode.get(metricCode), usedAfter)
                );
                membership.setCharge(charge);
            }
            case BINARY -> throw new ValidationException("BINARY billable metrics do not accept usage events.");
            default -> throw new ValidationException("Unsupported charge model: " + chargeModel);
        }
        membership.setMeta(metaNode);
        membership.setUsage(usageNode);
        Membership savedMembership = membershipRepository.save(membership);

        if (chargeModel == ChargeModel.FIXED
                && allocatedUnits != null
                && allocatedUnits.signum() > 0
                && usedAfter.compareTo(usedBefore) > 0) {
            for (int threshold : QUOTA_THRESHOLDS) {
                BigDecimal thresholdAmount = allocatedUnits
                        .multiply(BigDecimal.valueOf(threshold))
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP);
                boolean crossedBefore = thresholdAmount.compareTo(usedBefore) <= 0;
                boolean crossedAfter = thresholdAmount.compareTo(usedAfter) <= 0;
                if (crossedBefore || !crossedAfter) {
                    continue;
                }
                ObjectNode payload = JsonNodeFactory.instance.objectNode();
                payload.put("membershipId", savedMembership.getId().toString());
                payload.put("userId", user.getId().toString());
                payload.put("externalId", user.getExternalId());
                payload.put("billableMetricCode", metricCode);
                payload.put("threshold", threshold);
                payload.set("usedUnits", JsonNodeFactory.instance.numberNode(usedAfter));
                payload.set("allocatedUnits", JsonNodeFactory.instance.numberNode(allocatedUnits));
                payload.put(
                        "message",
                        "Usage for metric '" + metricCode + "' reached " + threshold
                                + "% of the allocated quota ("
                                + MoneyUtils.formatUnits(usedAfter) + "/"
                                + MoneyUtils.formatUnits(allocatedUnits) + ")."
                );
                webhookService.enqueue(projectId, WebhookEventType.USAGE_THRESHOLD_REACHED, payload);
            }
        }

        UsageEvent event = new UsageEvent();
        event.setProjectId(projectId);
        event.setUserId(user.getId());
        event.setBillableMetricId(context.billableMetric().getId());
        event.setMembershipId(savedMembership.getId());
        event.setTimestamp(timestamp);
        event.setOperation(UsageOperation.CONSUME);
        event.setUnits(eventUnits);
        event.setMetadata(metadata);
        return UsageEventResponse.from(
                usageEventRepository.save(event),
                usedAfter,
                eventUnits,
                availableUnits,
                charge
        );
    }
}
