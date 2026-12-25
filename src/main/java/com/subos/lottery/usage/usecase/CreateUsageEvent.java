package com.subos.lottery.usage.usecase;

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
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculator;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.lottery.common.exception.QuotaExceededException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.entity.Customer;
import com.subos.lottery.entity.Membership;
import com.subos.lottery.entity.UsageEvent;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.MembershipService.ActiveMetricContext;
import com.subos.lottery.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.lottery.usage.enums.UsageOperation;
import com.subos.lottery.usage.repository.UsageEventRepository;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;

@Service
public class CreateUsageEvent {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int[] QUOTA_THRESHOLDS = {90, 95, 100};

    private final UsageEventRepository usageEventRepository;
    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final WebhookService webhookService;

    public CreateUsageEvent(
            UsageEventRepository usageEventRepository,
            CustomerRepository customerRepository,
            MembershipRepository membershipRepository,
            MembershipService membershipService,
            ChargeCalculatorRegistry calculatorRegistry,
            WebhookService webhookService
    ) {
        this.usageEventRepository = usageEventRepository;
        this.customerRepository = customerRepository;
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

        BigDecimal rawUnits = request.units();
        if (rawUnits == null) {
            JsonNode unitsNode = rawMetadata != null && rawMetadata.isObject()
                    ? rawMetadata.get("units")
                    : null;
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
        if (MoneyUtils.isNegative(rawUnits)) {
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

        Customer customer = customerRepository.getByProjectIdAndExternalId(projectId, externalId);
        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, customer.getId());
        if (activeMemberships.isEmpty()) {
            throw new ResourceNotFoundException("No active membership found for customer: " + externalId);
        }
        Membership membership = activeMemberships.getFirst();
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                metricCode
        );

        ObjectNode metaNode = membership.getMeta() != null && membership.getMeta().isObject()
                ? (ObjectNode) membership.getMeta().deepCopy()
                : JsonNodeFactory.instance.objectNode();
        ObjectNode usageNode = membership.getUsage() != null && membership.getUsage().isObject()
                ? (ObjectNode) membership.getUsage().deepCopy()
                : JsonNodeFactory.instance.objectNode();
        JsonNode usedNode = usageNode.get(metricCode);
        BigDecimal usedBefore = usedNode != null && usedNode.isNumber()
                ? MoneyUtils.scale(usedNode.decimalValue())
                : MoneyUtils.zero();

        ChargeModel chargeModel = context.charge().getChargeModel();
        BigDecimal usedAfter = usedBefore;
        BigDecimal availableUnits = null;
        BigDecimal allocatedUnits = null;

        switch (chargeModel) {
            case FIXED -> {
                JsonNode allocatedNode = metaNode.get(metricCode);
                if (allocatedNode == null || !allocatedNode.isNumber()) {
                    throw new ValidationException("FIXED metric meta value is not numeric.");
                }
                BigDecimal allocated = allocatedNode.decimalValue();
                BigDecimal gracePercentage = context.charge().getGracePercentage();
                BigDecimal graceUnits = MoneyUtils.isPositive(allocated) && MoneyUtils.isPositive(gracePercentage)
                        ? allocated.multiply(gracePercentage).divide(HUNDRED, 0, RoundingMode.CEILING)
                        : BigDecimal.ZERO;
                BigDecimal totalAllowed = allocated.add(graceUnits);
                BigDecimal remainingWithGrace = totalAllowed.subtract(usedBefore);
                if (MoneyUtils.isPositive(eventUnits)) {
                    if (!MoneyUtils.isPositive(remainingWithGrace)) {
                        throw new QuotaExceededException(
                                "Usage quota is exhausted for this metric. Available units including grace: 0."
                        );
                    }
                    if (MoneyUtils.exceeds(eventUnits, remainingWithGrace)) {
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
                if (MoneyUtils.isPositive(rawRemaining)) {
                    availableUnits = MoneyUtils.scale(rawRemaining);
                } else if (MoneyUtils.isPositive(graceRemaining)) {
                    availableUnits = MoneyUtils.scale(graceRemaining);
                } else {
                    availableUnits = MoneyUtils.zero();
                }
                allocatedUnits = allocated;
            }
            case VOLUME_BASED -> {
                usedAfter = usedBefore.add(eventUnits);
                usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(usedAfter));
                ChargeCalculator calculator = calculatorRegistry.require(ChargeModel.VOLUME_BASED);
                BigDecimal charge = calculator.calculateCharge(metaNode.get(metricCode), usedAfter);
                membership.setCharge(MoneyUtils.scale(charge));
            }
            case BINARY -> throw new ValidationException("BINARY billable metrics do not accept usage events.");
            default -> throw new ValidationException("Unsupported charge model: " + chargeModel);
        }
        membership.setMeta(metaNode);
        membership.setUsage(usageNode);
        Membership savedMembership = membershipRepository.save(membership);

        if (chargeModel == ChargeModel.FIXED
                && allocatedUnits != null
                && MoneyUtils.isPositive(allocatedUnits)
                && MoneyUtils.exceeds(usedAfter, usedBefore)) {
            for (int threshold : QUOTA_THRESHOLDS) {
                BigDecimal thresholdAmount = allocatedUnits
                        .multiply(BigDecimal.valueOf(threshold))
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP);
                boolean crossedBefore = !MoneyUtils.exceeds(thresholdAmount, usedBefore);
                boolean crossedAfter = !MoneyUtils.exceeds(thresholdAmount, usedAfter);
                if (crossedBefore || !crossedAfter) {
                    continue;
                }
                ObjectNode payload = JsonNodeFactory.instance.objectNode();
                payload.put("membershipId", savedMembership.getId().toString());
                payload.put("customerId", customer.getId().toString());
                payload.put("externalId", customer.getExternalId());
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
        event.setCustomerId(customer.getId());
        event.setBillableMetricId(context.billableMetric().getId());
        event.setMembershipId(savedMembership.getId());
        event.setTimestamp(timestamp);
        event.setOperation(UsageOperation.CONSUME);
        event.setUnits(eventUnits);
        event.setUnitsUsed(usedAfter);
        event.setAvailableUnits(availableUnits);
        event.setMetadata(metadata);
        return UsageEventResponse.from(usageEventRepository.save(event));
    }
}
