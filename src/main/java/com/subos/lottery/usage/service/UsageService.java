package com.subos.lottery.usage.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import com.subos.lottery.entity.Charge;
import com.subos.lottery.entity.Customer;
import com.subos.lottery.entity.Membership;
import com.subos.lottery.entity.UsageEvent;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.MembershipService.ActiveMetricContext;
import com.subos.lottery.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.lottery.usage.enums.UsageOperation;
import com.subos.lottery.usage.repository.UsageEventRepository;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;

@Service
public class UsageService {

    private static final Logger log = LoggerFactory.getLogger(UsageService.class);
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
    public UsageEventResponse addUsage(UUID projectId, AddUsageEventRequest request) {
        return applyEvent(
                projectId,
                request.externalId(),
                request.billableMetricCode(),
                request.timestamp(),
                UsageOperation.ADD,
                request.units(),
                request.metadata()
        );
    }

    @Transactional
    public UsageEventResponse resetUsage(UUID projectId, ResetUsageEventRequest request) {
        return applyEvent(
                projectId,
                request.externalId(),
                request.billableMetricCode(),
                request.timestamp(),
                UsageOperation.RESET,
                request.resetValue(),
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
        validateUsageIdentity(externalId, billableMetricCode);
        Customer customer = requireCustomer(projectId, externalId);
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                billableMetricCode
        );
        Membership membership = context.membership();
        Charge charge = context.charge();
        ChargeModel chargeModel = charge.getChargeModel();
        BigDecimal usedUnits = readUsage(membership.getUsage(), billableMetricCode);
        BigDecimal requested = MoneyUtils.scaledOrNull(requestedUnits);
        JsonNode metaValue = membership.getMeta() == null
                ? null
                : membership.getMeta().get(billableMetricCode);
        log.debug(
                "Checking usage for project={}, customer={}, metric={}, chargeModel={}",
                projectId,
                externalId,
                billableMetricCode,
                chargeModel
        );

        switch (chargeModel) {
            case BINARY:
                return checkBinaryUsage(billableMetricCode, metaValue, requested);
            case FIXED:
                return checkFixedUsage(
                        billableMetricCode,
                        metaValue,
                        charge,
                        requested,
                        usedUnits
                );
            case VOLUME_BASED:
                return checkVolumeUsage(billableMetricCode, requested, usedUnits);
            default:
                throw unsupportedChargeModel(chargeModel);
        }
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
        validateEvent(timestamp, externalId, metricCode, units);
        BigDecimal eventUnits = MoneyUtils.scale(units);
        Customer customer = requireCustomer(projectId, externalId);
        Membership membership = lockActiveMembership(projectId, customer.getId(), externalId);
        ActiveMetricContext context = membershipService.requireActiveMetricContext(
                projectId,
                customer.getId(),
                metricCode
        );

        ObjectNode metaNode = copyObject(membership.getMeta());
        ObjectNode usageNode = copyObject(membership.getUsage());
        BigDecimal usedBefore = readUsage(usageNode, metricCode);
        ChargeModel chargeModel = context.charge().getChargeModel();
        log.debug(
                "Applying usage operation={} for project={}, customer={}, metric={}, chargeModel={}, units={}",
                operation,
                projectId,
                externalId,
                metricCode,
                chargeModel,
                eventUnits
        );

        UsageChange change;
        switch (chargeModel) {
            case FIXED:
                change = applyFixedUsage(
                        metaNode,
                        usageNode,
                        context.charge(),
                        metricCode,
                        usedBefore,
                        operation,
                        eventUnits
                );
                break;
            case VOLUME_BASED:
                change = applyVolumeUsage(
                        metaNode,
                        usageNode,
                        membership,
                        metricCode,
                        usedBefore,
                        operation,
                        eventUnits
                );
                break;
            case BINARY:
                throw new ValidationException("BINARY billable metrics do not accept usage events.");
            default:
                throw unsupportedChargeModel(chargeModel);
        }

        membership.setMeta(metaNode);
        membership.setUsage(usageNode);
        Membership savedMembership = membershipRepository.save(membership);
        if (change.allocatedUnits() != null) {
            enqueueThresholdWebhooks(
                    projectId,
                    customer,
                    savedMembership,
                    metricCode,
                    change.allocatedUnits(),
                    usedBefore,
                    change.usedAfter()
            );
        }

        UsageEvent event = new UsageEvent();
        event.setProjectId(projectId);
        event.setCustomerId(customer.getId());
        event.setBillableMetricId(context.billableMetric().getId());
        event.setMembershipId(savedMembership.getId());
        event.setTimestamp(timestamp);
        event.setOperation(operation);
        event.setUnits(eventUnits);
        event.setUnitsUsed(change.usedAfter());
        event.setAvailableUnits(change.availableUnits());
        event.setMetadata(buildMetadata(rawMetadata, operation, eventUnits));
        return UsageEventResponse.from(usageEventRepository.save(event));
    }

    private UsageChange applyFixedUsage(
            ObjectNode metaNode,
            ObjectNode usageNode,
            Charge charge,
            String metricCode,
            BigDecimal currentUsed,
            UsageOperation operation,
            BigDecimal units
    ) {
        BigDecimal allocated = requireNumericMeta(metaNode, metricCode);
        BigDecimal totalAllowed = allocated.add(graceUnits(allocated, charge.getGracePercentage()));
        BigDecimal newUsed;

        switch (operation) {
            case CONSUME:
                newUsed = consumeQuota(currentUsed, totalAllowed, units);
                break;
            case ADD:
                newUsed = restoreCredits(currentUsed, units);
                break;
            case RESET:
                newUsed = resetQuota(totalAllowed, units);
                break;
            default:
                throw new ValidationException("Unsupported usage operation: " + operation);
        }

        usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(newUsed));
        BigDecimal available = availableFixedUnits(allocated, totalAllowed, newUsed);
        return new UsageChange(newUsed, available, allocated);
    }

    private UsageChange applyVolumeUsage(
            ObjectNode metaNode,
            ObjectNode usageNode,
            Membership membership,
            String metricCode,
            BigDecimal currentUsed,
            UsageOperation operation,
            BigDecimal units
    ) {
        BigDecimal newUsed;
        switch (operation) {
            case CONSUME:
                newUsed = currentUsed.add(units);
                break;
            case ADD:
                newUsed = restoreCredits(currentUsed, units);
                break;
            case RESET:
                newUsed = units;
                break;
            default:
                throw new ValidationException("Unsupported usage operation: " + operation);
        }

        usageNode.set(metricCode, JsonNodeFactory.instance.numberNode(newUsed));
        ChargeCalculator calculator = calculatorRegistry.require(ChargeModel.VOLUME_BASED);
        BigDecimal charge = calculator.calculateCharge(metaNode.get(metricCode), newUsed);
        membership.setCharge(MoneyUtils.scale(charge));
        return new UsageChange(newUsed, null, null);
    }

    private BigDecimal consumeQuota(BigDecimal currentUsed, BigDecimal totalAllowed, BigDecimal units) {
        if (MoneyUtils.isPositive(units)) {
            BigDecimal remainingWithGrace = totalAllowed.subtract(currentUsed);
            if (!MoneyUtils.isPositive(remainingWithGrace)) {
                throw new QuotaExceededException(
                        "Usage quota is exhausted for this metric. Available units including grace: 0."
                );
            }
            if (MoneyUtils.exceeds(units, remainingWithGrace)) {
                throw new QuotaExceededException(
                        "Cannot use " + MoneyUtils.formatUnits(units) + " units. Available units including grace: "
                                + MoneyUtils.formatUnits(remainingWithGrace)
                );
            }
        }
        return currentUsed.add(units);
    }

    private BigDecimal restoreCredits(BigDecimal currentUsed, BigDecimal units) {
        if (!MoneyUtils.isPositive(units)) {
            throw new ValidationException("ADD units must be greater than zero.");
        }
        if (MoneyUtils.exceeds(units, currentUsed)) {
            throw new ValidationException(
                    "Cannot add " + MoneyUtils.formatUnits(units) + " credits. Only "
                            + MoneyUtils.formatUnits(currentUsed) + " units are currently used."
            );
        }
        return currentUsed.subtract(units);
    }

    private BigDecimal resetQuota(BigDecimal totalAllowed, BigDecimal units) {
        if (MoneyUtils.exceeds(units, totalAllowed)) {
            throw new QuotaExceededException(
                    "Cannot reset usage to " + MoneyUtils.formatUnits(units)
                            + " units. Maximum allowed with grace is " + MoneyUtils.formatUnits(totalAllowed) + " units."
            );
        }
        return units;
    }

    private UsageCheckResponse checkBinaryUsage(
            String metricCode,
            JsonNode metaValue,
            BigDecimal requested
    ) {
        boolean available = metaValue != null && metaValue.isBoolean() && metaValue.booleanValue();
        return new UsageCheckResponse(metricCode, available, requested, null, null);
    }

    private UsageCheckResponse checkFixedUsage(
            String metricCode,
            JsonNode metaValue,
            Charge charge,
            BigDecimal requested,
            BigDecimal usedUnits
    ) {
        if (metaValue == null || !metaValue.isNumber()) {
            throw new ValidationException("FIXED metric meta value is not numeric.");
        }
        BigDecimal allocated = metaValue.decimalValue();
        BigDecimal totalAllowed = allocated.add(graceUnits(allocated, charge.getGracePercentage()));
        BigDecimal remainingWithGrace = totalAllowed.subtract(usedUnits);
        boolean available;
        if (!MoneyUtils.isPositive(remainingWithGrace)) {
            available = false;
        } else if (requested == null) {
            available = true;
        } else {
            available = MoneyUtils.isNonNegative(requested) && !MoneyUtils.exceeds(requested, remainingWithGrace);
        }
        BigDecimal availableUnits = availableFixedUnits(allocated, totalAllowed, usedUnits);
        return new UsageCheckResponse(
                metricCode,
                available,
                requested,
                availableUnits,
                usedUnits
        );
    }

    private UsageCheckResponse checkVolumeUsage(
            String metricCode,
            BigDecimal requested,
            BigDecimal usedUnits
    ) {
        boolean available = requested == null || MoneyUtils.isNonNegative(requested);
        return new UsageCheckResponse(metricCode, available, requested, null, usedUnits);
    }

    private BigDecimal availableFixedUnits(
            BigDecimal allocated,
            BigDecimal totalAllowed,
            BigDecimal used
    ) {
        BigDecimal rawRemaining = allocated.subtract(used);
        if (MoneyUtils.isPositive(rawRemaining)) {
            return MoneyUtils.scale(rawRemaining);
        }
        BigDecimal graceRemaining = totalAllowed.subtract(used);
        if (MoneyUtils.isPositive(graceRemaining)) {
            return MoneyUtils.scale(graceRemaining);
        }
        return MoneyUtils.zero();
    }

    private void validateEvent(
            Instant timestamp,
            String externalId,
            String metricCode,
            BigDecimal units
    ) {
        if (units == null) {
            throw new ValidationException("Usage units are required.");
        }
        if (MoneyUtils.isNegative(units)) {
            throw new ValidationException("Usage units cannot be negative.");
        }
        if (timestamp == null) {
            throw new ValidationException("timestamp is required.");
        }
        validateUsageIdentity(externalId, metricCode);
    }

    private void validateUsageIdentity(String externalId, String metricCode) {
        if (!StringUtils.hasText(externalId)) {
            throw new ValidationException("externalId is required.");
        }
        if (!StringUtils.hasText(metricCode)) {
            throw new ValidationException("billableMetricCode is required.");
        }
    }

    private Membership lockActiveMembership(UUID projectId, UUID customerId, String externalId) {
        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, customerId);
        if (activeMemberships.isEmpty()) {
            throw new ResourceNotFoundException("No active membership found for customer: " + externalId);
        }
        return activeMemberships.getFirst();
    }

    private BigDecimal resolveRequestedUnits(BigDecimal directUnits, JsonNode metadata) {
        if (directUnits != null) {
            return MoneyUtils.scale(directUnits);
        }
        JsonNode unitsNode = metadata == null || !metadata.isObject()
                ? null
                : metadata.get("units");
        if (unitsNode == null || unitsNode.isNull()) {
            throw new ValidationException("units is required (top-level units or metadata.units).");
        }
        if (unitsNode.isNumber()) {
            return MoneyUtils.scale(unitsNode.decimalValue());
        }
        if (unitsNode.isTextual()) {
            String text = unitsNode.asText().trim();
            try {
                return MoneyUtils.scale(new BigDecimal(text));
            } catch (NumberFormatException exception) {
                throw new ValidationException("units must be numeric.");
            }
        }
        throw new ValidationException("units must be numeric.");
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
        if (!MoneyUtils.isPositive(allocated) || !MoneyUtils.exceeds(afterUsed, beforeUsed)) {
            return;
        }
        for (int threshold : QUOTA_THRESHOLDS) {
            BigDecimal thresholdAmount = allocated
                    .multiply(BigDecimal.valueOf(threshold))
                    .divide(HUNDRED, 6, RoundingMode.HALF_UP);
            boolean crossedBefore = !MoneyUtils.exceeds(thresholdAmount, beforeUsed);
            boolean crossedAfter = !MoneyUtils.exceeds(thresholdAmount, afterUsed);
            if (crossedBefore || !crossedAfter) {
                continue;
            }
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
                            + MoneyUtils.formatUnits(afterUsed) + "/" + MoneyUtils.formatUnits(allocated) + ")."
            );
            webhookService.enqueue(projectId, WebhookEventType.USAGE_THRESHOLD_REACHED, payload);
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

    private BigDecimal requireNumericMeta(ObjectNode metaNode, String metricCode) {
        JsonNode allocatedNode = metaNode.get(metricCode);
        if (allocatedNode == null || !allocatedNode.isNumber()) {
            throw new ValidationException("FIXED metric meta value is not numeric.");
        }
        return allocatedNode.decimalValue();
    }

    private BigDecimal graceUnits(BigDecimal allocatedUnits, BigDecimal gracePercentage) {
        if (!MoneyUtils.isPositive(allocatedUnits) || !MoneyUtils.isPositive(gracePercentage)) {
            return BigDecimal.ZERO;
        }
        return allocatedUnits.multiply(gracePercentage)
                .divide(HUNDRED, 0, RoundingMode.CEILING);
    }

    private ValidationException unsupportedChargeModel(ChargeModel chargeModel) {
        return new ValidationException("Unsupported charge model: " + chargeModel);
    }

    private Customer requireCustomer(UUID projectId, String externalId) {
        return customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }

    private record UsageChange(
            BigDecimal usedAfter,
            BigDecimal availableUnits,
            BigDecimal allocatedUnits
    ) {
    }
}
