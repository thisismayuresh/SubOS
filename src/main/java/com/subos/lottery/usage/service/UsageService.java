package com.subos.lottery.usage.service;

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
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.membership.entity.Membership;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.MembershipService.ActiveMetricContext;
import com.subos.lottery.plans.entity.Charge;
import com.subos.lottery.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;
import com.subos.lottery.usage.entity.UsageEvent;
import com.subos.lottery.usage.enums.UsageOperation;
import com.subos.lottery.usage.repository.UsageEventRepository;

@Service
public class UsageService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int[] QUOTA_THRESHOLDS = {90, 95, 100};

    private final UsageEventRepository usageEventRepository;
    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final WebhookService webhookService;

    public UsageService(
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
    public UsageEventResponse recordUsage(UUID projectId, CreateUsageEventRequest request) {
        BigDecimal units = resolveRequestedUnits(request.units(), request.metadata());
        return applyEvent(
                projectId,
                request.externalId(),
                request.billableMetricCode(),
                request.timestamp(),
                UsageOperation.CONSUME,
                units,
                request.metadata()
        );
    }

    @Transactional
    public UsageEventResponse resetUsage(UUID projectId, ResetUsageEventRequest request) {
        BigDecimal resetValue = MoneyUtils.scale(request.resetValue());
        if (resetValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("resetValue must be zero or greater.");
        }
        return applyEvent(
                projectId,
                request.externalId(),
                request.billableMetricCode(),
                request.timestamp(),
                UsageOperation.RESET,
                resetValue,
                request.metadata()
        );
    }

    @Transactional(readOnly = true)
    public UsageCheckResponse checkUsage(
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
        Customer customer = requireCustomer(projectId, externalId);
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                billableMetricCode
        );
        Membership membership = context.membership();
        JsonNode metaValue = metricValue(membership.getMeta(), billableMetricCode);
        BigDecimal requested = requestedUnits == null ? null : MoneyUtils.scale(requestedUnits);

        ChargeModel chargeModel = context.charge().getChargeModel();
        UsageCheckResponse response;
        switch (chargeModel) {
            case BINARY:
                response = evaluateBinaryUsage(billableMetricCode, metaValue, requested);
                break;
            case FIXED:
                response = evaluateFixedUsage(billableMetricCode, metaValue, requested, membership);
                break;
            case VOLUME_BASED:
                response = evaluateVolumeBasedUsage(billableMetricCode, requested, membership);
                break;
            default:
                throw new ValidationException("Unsupported charge model: " + chargeModel);
        }
        return response;
    }

    private UsageCheckResponse evaluateBinaryUsage(
            String billableMetricCode,
            JsonNode metaValue,
            BigDecimal requested
    ) {
        boolean available = metaValue != null && metaValue.isBoolean() && metaValue.booleanValue();
        return new UsageCheckResponse(
                billableMetricCode,
                available,
                requested,
                null,
                null
        );
    }

    private UsageCheckResponse evaluateFixedUsage(
            String billableMetricCode,
            JsonNode metaValue,
            BigDecimal requested,
            Membership membership
    ) {
        if (metaValue == null || !metaValue.isNumber()) {
            throw new ValidationException("FIXED metric meta value is not numeric.");
        }
        BigDecimal allocated = metaValue.decimalValue();
        BigDecimal used = readUsage(membership.getUsage(), billableMetricCode);
        BigDecimal remaining = allocated.subtract(used);

        boolean available;
        if (requested == null) {
            available = remaining.compareTo(BigDecimal.ZERO) > 0;
        } else {
            available = requested.compareTo(BigDecimal.ZERO) >= 0
                    && remaining.compareTo(BigDecimal.ZERO) > 0
                    && requested.compareTo(remaining) <= 0;
        }
        BigDecimal displayAvailable = remaining.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtils.scale(remaining)
                : MoneyUtils.zero();
        return new UsageCheckResponse(
                billableMetricCode,
                available,
                requested,
                displayAvailable,
                used
        );
    }

    private UsageCheckResponse evaluateVolumeBasedUsage(
            String billableMetricCode,
            BigDecimal requested,
            Membership membership
    ) {
        BigDecimal used = readUsage(membership.getUsage(), billableMetricCode);
        boolean available = true;
        if (requested != null) {
            available = used.add(requested).compareTo(BigDecimal.ZERO) >= 0;
        }
        return new UsageCheckResponse(
                billableMetricCode,
                available,
                requested,
                null,
                used
        );
    }

    private UsageEventResponse applyEvent(
            UUID projectId,
            String externalId,
            String metricCode,
            Instant timestamp,
            UsageOperation operation,
            BigDecimal units,
            JsonNode rawMetadata
    ) {
        if (units == null) {
            throw new ValidationException("Usage units are required.");
        }
        if (timestamp == null) {
            throw new ValidationException("timestamp is required.");
        }
        if (!StringUtils.hasText(externalId)) {
            throw new ValidationException("externalId is required.");
        }
        if (!StringUtils.hasText(metricCode)) {
            throw new ValidationException("billableMetricCode is required.");
        }
        Customer customer = requireCustomer(projectId, externalId);

        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, customer.getId());
        if (activeMemberships.isEmpty()) {
            throw new ResourceNotFoundException("No active membership found for customer: " + externalId);
        }
        Membership lockedMembership = activeMemberships.getFirst();
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                metricCode
        );
        Membership membership = context.membership();
        if (!membership.getId().equals(lockedMembership.getId())) {
            membership = lockedMembership;
        }
        Charge charge = context.charge();
        String metric = charge.getBillableMetric().getCode();

        ObjectNode metaNode = copyObject(membership.getMeta());
        ObjectNode usageNode = copyObject(membership.getUsage());
        BigDecimal currentUsed = readUsage(usageNode, metric);
        BigDecimal newUsed;
        BigDecimal availableUnits;
        BigDecimal allocated = null;

        switch (charge.getChargeModel()) {
            case BINARY -> throw new ValidationException("BINARY billable metrics do not accept usage events.");
            case FIXED -> {
                JsonNode allocatedNode = metaNode.get(metric);
                if (allocatedNode == null || !allocatedNode.isNumber()) {
                    throw new ValidationException("FIXED metric meta value is not numeric.");
                }
                allocated = allocatedNode.decimalValue();
                BigDecimal graceUnits = graceUnits(allocated, charge.getGracePercentage());
                BigDecimal totalAllowed = allocated.add(graceUnits);
                if (operation == UsageOperation.CONSUME) {
                    if (units.compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal remainingWithGrace = totalAllowed.subtract(currentUsed);
                        if (remainingWithGrace.compareTo(BigDecimal.ZERO) <= 0
                                || units.compareTo(remainingWithGrace) > 0) {
                            throw new QuotaExceededException(
                                    "Cannot use " + formatUnits(units) + " units for metric '" + metric
                                            + "'. Available units including grace: "
                                            + formatUnits(remainingWithGrace.max(BigDecimal.ZERO))
                            );
                        }
                    }
                    newUsed = currentUsed.add(units);
                } else {
                    newUsed = units;
                    if (newUsed.compareTo(totalAllowed) > 0) {
                        throw new QuotaExceededException(
                                "Cannot reset metric '" + metric + "' to " + formatUnits(newUsed)
                                        + " units. Maximum allowed with grace is "
                                        + formatUnits(totalAllowed)
                        );
                    }
                }
                if (newUsed.compareTo(BigDecimal.ZERO) < 0) {
                    throw new ValidationException(
                            "Usage for metric '" + metric + "' cannot become negative."
                    );
                }
                newUsed = MoneyUtils.scale(newUsed);
                usageNode.set(metric, JsonNodeFactory.instance.numberNode(newUsed));
                BigDecimal rawAvailable = allocated.subtract(newUsed);
                BigDecimal withGrace = totalAllowed.subtract(newUsed);
                if (rawAvailable.compareTo(BigDecimal.ZERO) <= 0
                        && withGrace.compareTo(BigDecimal.ZERO) > 0) {
                    availableUnits = MoneyUtils.scale(withGrace);
                } else {
                    availableUnits = rawAvailable.compareTo(BigDecimal.ZERO) > 0
                            ? MoneyUtils.scale(rawAvailable)
                            : MoneyUtils.zero();
                }
            }
            case VOLUME_BASED -> {
                newUsed = operation == UsageOperation.CONSUME
                        ? currentUsed.add(units)
                        : units;
                if (newUsed.compareTo(BigDecimal.ZERO) < 0) {
                    throw new ValidationException(
                            "Usage for metric '" + metric + "' cannot become negative."
                    );
                }
                newUsed = MoneyUtils.scale(newUsed);
                usageNode.set(metric, JsonNodeFactory.instance.numberNode(newUsed));
                JsonNode tiers = metaNode.get(metric);
                ChargeCalculator calculator = calculatorRegistry.require(ChargeModel.VOLUME_BASED);
                membership.setCharge(calculator.calculateCharge(tiers, newUsed));
                availableUnits = null;
            }
            default -> throw new ValidationException("Unsupported charge model: " + charge.getChargeModel());
        }

        membership.setMeta(metaNode);
        membership.setUsage(usageNode);
        Membership savedMembership = membershipRepository.save(membership);

        if (context.charge().getChargeModel() == ChargeModel.FIXED && allocated != null) {
            enqueueThresholdWebhooks(
                    projectId,
                    customer,
                    savedMembership,
                    metric,
                    allocated,
                    currentUsed,
                    newUsed
            );
        }

        UsageEvent event = new UsageEvent();
        event.setProjectId(projectId);
        event.setCustomerId(customer.getId());
        event.setBillableMetricId(context.billableMetric().getId());
        event.setMembershipId(savedMembership.getId());
        event.setTimestamp(timestamp);
        event.setOperation(operation);
        event.setUnits(units);
        event.setUnitsUsed(newUsed);
        event.setAvailableUnits(availableUnits);
        event.setMetadata(buildMetadata(rawMetadata, operation, units));
        UsageEvent savedEvent = usageEventRepository.save(event);
        return UsageEventResponse.from(savedEvent);
    }

    private BigDecimal resolveRequestedUnits(BigDecimal directUnits, JsonNode metadata) {
        if (directUnits != null) {
            return MoneyUtils.scale(directUnits);
        }
        if (metadata != null && metadata.isObject()) {
            JsonNode unitsNode = metadata.get("units");
            if (unitsNode != null && unitsNode.isNumber()) {
                return MoneyUtils.scale(unitsNode.decimalValue());
            }
            if (unitsNode != null && unitsNode.isTextual() && StringUtils.hasText(unitsNode.asText())) {
                try {
                    return MoneyUtils.scale(new BigDecimal(unitsNode.asText().trim()));
                } catch (NumberFormatException exception) {
                    throw new ValidationException("units must be numeric.");
                }
            }
        }
        throw new ValidationException("units is required (top-level units or metadata.units).");
    }

    private void enqueueThresholdWebhooks(
            UUID projectId,
            Customer customer,
            Membership membership,
            String metricCode,
            BigDecimal allocated,
            BigDecimal beforeUsed,
            BigDecimal afterUsed
    ) {
        if (allocated.compareTo(BigDecimal.ZERO) <= 0
                || afterUsed.compareTo(beforeUsed) <= 0) {
            return;
        }
        for (int threshold : QUOTA_THRESHOLDS) {
            BigDecimal thresholdAmount = allocated
                    .multiply(BigDecimal.valueOf(threshold))
                    .divide(HUNDRED, 6, RoundingMode.HALF_UP);
            boolean crossedBefore = beforeUsed.compareTo(thresholdAmount) >= 0;
            boolean crossedAfter = afterUsed.compareTo(thresholdAmount) >= 0;
            if (!crossedBefore && crossedAfter) {
                ObjectNode payload = JsonNodeFactory.instance.objectNode();
                payload.put("membershipId", membership.getId().toString());
                payload.put("customerId", customer.getId().toString());
                payload.put("externalId", customer.getExternalId());
                payload.put("billableMetricCode", metricCode);
                payload.put("threshold", threshold);
                payload.set("usedUnits", JsonNodeFactory.instance.numberNode(afterUsed));
                payload.set("allocatedUnits", JsonNodeFactory.instance.numberNode(allocated));
                payload.put(
                        "message",
                        "Usage for metric '" + metricCode + "' reached " + threshold
                                + "% of the allocated quota ("
                                + formatUnits(afterUsed) + "/" + formatUnits(allocated) + ")."
                );
                webhookService.enqueue(projectId, WebhookEventType.USAGE_THRESHOLD_REACHED, payload);
            }
        }
    }

    private ObjectNode buildMetadata(JsonNode rawMetadata, UsageOperation operation, BigDecimal units) {
        ObjectNode result = JsonNodeFactory.instance.objectNode();
        if (rawMetadata != null && !rawMetadata.isNull() && !rawMetadata.isMissingNode()) {
            if (!rawMetadata.isObject()) {
                throw new ValidationException("metadata must be a JSON object.");
            }
            result.setAll((ObjectNode) rawMetadata.deepCopy());
        }
        result.put("operation", operation.name().toLowerCase(Locale.ROOT));
        result.set("units", JsonNodeFactory.instance.numberNode(units));
        return result;
    }

    private ObjectNode copyObject(JsonNode node) {
        if (node != null && node.isObject()) {
            return (ObjectNode) node.deepCopy();
        }
        return JsonNodeFactory.instance.objectNode();
    }

    private BigDecimal readUsage(JsonNode usageNode, String metricCode) {
        if (usageNode == null || !usageNode.isObject()) {
            return MoneyUtils.zero();
        }
        JsonNode value = usageNode.get(metricCode);
        if (value == null || !value.isNumber()) {
            return MoneyUtils.zero();
        }
        return MoneyUtils.scale(value.decimalValue());
    }

    private JsonNode metricValue(JsonNode metaNode, String metricCode) {
        if (metaNode == null || !metaNode.isObject()) {
            return null;
        }
        return metaNode.get(metricCode);
    }

    private BigDecimal graceUnits(BigDecimal allocatedUnits, BigDecimal gracePercentage) {
        if (allocatedUnits == null || allocatedUnits.compareTo(BigDecimal.ZERO) <= 0
                || gracePercentage == null || gracePercentage.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return allocatedUnits.multiply(gracePercentage)
                .divide(HUNDRED, 0, RoundingMode.CEILING);
    }

    private String formatUnits(BigDecimal units) {
        return units.stripTrailingZeros().toPlainString();
    }

    private Customer requireCustomer(UUID projectId, String externalId) {
        return customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }
}
