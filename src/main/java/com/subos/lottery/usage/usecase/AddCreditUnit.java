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
import com.subos.lottery.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.lottery.usage.enums.UsageOperation;
import com.subos.lottery.usage.repository.UsageEventRepository;

@Service
public class AddCreditUnit {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final UsageEventRepository usageEventRepository;
    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final ChargeCalculatorRegistry calculatorRegistry;

    public AddCreditUnit(
            UsageEventRepository usageEventRepository,
            CustomerRepository customerRepository,
            MembershipRepository membershipRepository,
            MembershipService membershipService,
            ChargeCalculatorRegistry calculatorRegistry
    ) {
        this.usageEventRepository = usageEventRepository;
        this.customerRepository = customerRepository;
        this.membershipRepository = membershipRepository;
        this.membershipService = membershipService;
        this.calculatorRegistry = calculatorRegistry;
    }

    @Transactional
    public UsageEventResponse execute(UUID projectId, AddUsageEventRequest request) {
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
        if (request.units() == null) {
            throw new ValidationException("Usage units are required.");
        }
        if (MoneyUtils.isNegative(request.units())) {
            throw new ValidationException("Usage units cannot be negative.");
        }
        BigDecimal eventUnits = MoneyUtils.scale(request.units());
        if (!MoneyUtils.isPositive(eventUnits)) {
            throw new ValidationException("ADD units must be greater than zero.");
        }

        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        if (rawMetadata != null && !rawMetadata.isNull() && !rawMetadata.isMissingNode()) {
            if (!rawMetadata.isObject()) {
                throw new ValidationException("metadata must be a JSON object.");
            }
            metadata.setAll((ObjectNode) rawMetadata.deepCopy());
        }
        metadata.put("operation", UsageOperation.ADD.name().toLowerCase(Locale.ROOT));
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
                if (MoneyUtils.exceeds(eventUnits, usedBefore)) {
                    throw new ValidationException(
                            "Cannot add " + MoneyUtils.formatUnits(eventUnits) + " credits. Only "
                                    + MoneyUtils.formatUnits(usedBefore) + " units are currently used."
                    );
                }
                usedAfter = usedBefore.subtract(eventUnits);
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
            }
            case VOLUME_BASED -> {
                if (MoneyUtils.exceeds(eventUnits, usedBefore)) {
                    throw new ValidationException(
                            "Cannot add " + MoneyUtils.formatUnits(eventUnits) + " credits. Only "
                                    + MoneyUtils.formatUnits(usedBefore) + " units are currently used."
                    );
                }
                usedAfter = usedBefore.subtract(eventUnits);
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

        UsageEvent event = new UsageEvent();
        event.setProjectId(projectId);
        event.setCustomerId(customer.getId());
        event.setBillableMetricId(context.billableMetric().getId());
        event.setMembershipId(savedMembership.getId());
        event.setTimestamp(timestamp);
        event.setOperation(UsageOperation.ADD);
        event.setUnits(eventUnits);
        event.setUnitsUsed(usedAfter);
        event.setAvailableUnits(availableUnits);
        event.setMetadata(metadata);
        return UsageEventResponse.from(usageEventRepository.save(event));
    }
}
