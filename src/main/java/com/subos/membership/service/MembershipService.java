package com.subos.membership.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.entity.BillableMetric;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.billablemetric.service.charge.BinaryChargeCalculator;
import com.subos.billablemetric.service.charge.ChargeCalculator;
import com.subos.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.billablemetric.service.charge.FixedChargeCalculator;
import com.subos.common.exception.ConflictException;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.common.exception.ValidationException;
import com.subos.common.util.MoneyUtils;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;
import com.subos.membership.dto.MembershipDtos.ChargeSummary;
import com.subos.membership.dto.MembershipDtos.UserMetricsResponse;
import com.subos.membership.dto.MembershipDtos.MembershipResponse;
import com.subos.entity.Charge;
import com.subos.entity.Plan;
import com.subos.plans.enums.PlanInterval;
import com.subos.plans.repository.ChargeRepository;
import com.subos.plans.repository.PlanRepository;
import com.subos.webhook.enums.WebhookEventType;
import com.subos.webhook.service.WebhookService;
import com.subos.entity.Membership;
import com.subos.membership.enums.CancellationMode;
import com.subos.membership.repository.MembershipRepository;

@Service
public class MembershipService {

    private final MembershipRepository membershipRepository;
    private final PlanRepository planRepository;
    private final ChargeRepository chargeRepository;
    private final UserRepository userRepository;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final WebhookService webhookService;
    private final Clock clock;

    public MembershipService(
            MembershipRepository membershipRepository,
            PlanRepository planRepository,
            ChargeRepository chargeRepository,
            UserRepository userRepository,
            ChargeCalculatorRegistry calculatorRegistry,
            WebhookService webhookService,
            Clock clock
    ) {
        this.membershipRepository = membershipRepository;
        this.planRepository = planRepository;
        this.chargeRepository = chargeRepository;
        this.userRepository = userRepository;
        this.calculatorRegistry = calculatorRegistry;
        this.webhookService = webhookService;
        this.clock = clock;
    }

    @Transactional
    public Membership activateMembership(UUID projectId, UUID userId, Plan plan, String invoiceId) {
        LocalDate today = LocalDate.now(clock);
        List<Membership> currentlyActive = membershipRepository.findActiveForUpdate(projectId, userId);
        for (Membership activeMembership : currentlyActive) {
            activeMembership.setActive(false);
            if (activeMembership.getCanceledOn() == null) {
                activeMembership.setCanceledOn(today);
            }
        }

        Membership previousMembership = membershipRepository
                .findFirstByProjectIdAndUserIdOrderBySortOrderDesc(projectId, userId)
                .orElse(null);
        int nextSortOrder = previousMembership == null ? 1 : previousMembership.getSortOrder() + 1;

        Membership membership = new Membership();
        membership.setProjectId(projectId);
        membership.setUserId(userId);
        membership.setPlanId(plan.getId());
        membership.setSubscriptionId("wallet-" + UUID.randomUUID());
        membership.setMembershipDate(today);
        membership.setExpiryDate(calculateExpiryDate(today, plan, true));
        membership.setActive(true);
        membership.setSortOrder(nextSortOrder);
        membership.setCharge(MoneyUtils.zeroUsageCharge());
        membership.setInvoiceId(invoiceId);
        membership.setCurrency(plan.getCurrency());
        initializeMetaAndUsage(
                membership,
                plan,
                previousMembership == null ? null : previousMembership.getUsage()
        );

        Membership saved = membershipRepository.save(membership);

        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("membershipId", saved.getId().toString());
        payload.put("userId", userId.toString());
        payload.put("planId", plan.getId().toString());
        payload.put("planCode", plan.getCode());
        payload.put("membershipDate", saved.getMembershipDate().toString());
        payload.put("expiryDate", saved.getExpiryDate().toString());
        payload.put("invoiceId", invoiceId);
        webhookService.enqueue(projectId, WebhookEventType.MEMBERSHIP_PURCHASED, payload);

        return saved;
    }

    @Transactional(readOnly = true)
    public MembershipResponse getActiveSubscription(UUID projectId, String externalId) {
        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        Membership membership = membershipRepository
                .findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active membership found for user: " + externalId
                ));
        Plan plan = requirePlan(membership.getProjectId(), membership.getPlanId());
        return toResponse(membership, plan, user);
    }

    @Transactional(readOnly = true)
    public UserMetricsResponse getUserMetrics(UUID projectId, String externalId) {
        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        Membership membership = membershipRepository
                .findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active membership found for user: " + externalId
                ));
        Plan plan = requirePlan(projectId, membership.getPlanId());
        Map<String, Charge> chargesByCode = new LinkedHashMap<>();
        for (Charge charge : plan.getCharges()) {
            chargesByCode.put(normalizeMetricCode(charge.getBillableMetric().getCode()), charge);
        }
        Map<String, Object> metrics = new LinkedHashMap<>();
        JsonNode meta = membership.getMeta();
        if (meta != null && meta.isObject()) {
            List<String> metricCodes = new ArrayList<>();
            meta.fieldNames().forEachRemaining(metricCodes::add);
            for (String rawCode : metricCodes) {
                String metricCode = normalizeMetricCode(rawCode);
                JsonNode metaValue = meta.get(rawCode);
                Charge charge = chargesByCode.get(metricCode);
                if (charge == null) {
                    charge = findCharge(projectId, metricCode);
                }
                if (charge == null) {
                    continue;
                }
                BigDecimal used = readUsedUnits(membership.getUsage(), metricCode);
                switch (charge.getChargeModel()) {
                    case BINARY -> metrics.put(
                            metricCode,
                            metaValue != null && metaValue.isBoolean() && metaValue.booleanValue()
                    );
                    case FIXED -> {
                        JsonNode allocatedNode = metaValue != null
                                && (metaValue.isNumber() || FixedChargeCalculator.isUnlimited(metaValue))
                                ? metaValue
                                : charge.getProperties().get("units");
                        Map<String, Object> fixed = new LinkedHashMap<>();
                        fixed.put("used", used);
                        if (FixedChargeCalculator.isUnlimited(allocatedNode)) {
                            fixed.put("allocated", FixedChargeCalculator.UNLIMITED);
                            fixed.put("available", FixedChargeCalculator.UNLIMITED);
                            fixed.put("remaining", FixedChargeCalculator.UNLIMITED);
                        } else {
                            BigDecimal allocated = allocatedNode != null && allocatedNode.isNumber()
                                    ? allocatedNode.decimalValue()
                                    : BigDecimal.ZERO;
                            BigDecimal available = MoneyUtils.max(BigDecimal.ZERO, allocated.subtract(used));
                            fixed.put("allocated", MoneyUtils.scale(allocated));
                            fixed.put("available", MoneyUtils.scale(available));
                            fixed.put("remaining", MoneyUtils.scale(available));
                        }
                        metrics.put(metricCode, fixed);
                    }
                    case VOLUME_BASED -> {
                        Map<String, Object> volume = new LinkedHashMap<>();
                        volume.put("used", used);
                        volume.put("properties", metaValue);
                        metrics.put(metricCode, volume);
                    }
                }
            }
        }
        return new UserMetricsResponse(
                plan.getName(),
                plan.getCode(),
                membership.getCharge(),
                metrics
        );
    }

    @Transactional(readOnly = true)
    public ActiveMetricContext requireActiveMetricContext(UUID projectId, UUID userId, String metricCode) {
        String normalizedCode = normalizeMetricCode(metricCode);
        Membership membership = membershipRepository
                .findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("No active membership found for user."));
        JsonNode meta = membership.getMeta();
        if (meta == null || !meta.isObject() || !meta.has(normalizedCode)) {
            throw new ResourceNotFoundException(
                    "Billable metric '" + normalizedCode + "' is not purchased in the user's active membership."
            );
        }
        Plan plan = requirePlan(projectId, membership.getPlanId());
        for (Charge charge : plan.getCharges()) {
            if (normalizeMetricCode(charge.getBillableMetric().getCode()).equals(normalizedCode)) {
                return new ActiveMetricContext(membership, plan, charge, charge.getBillableMetric());
            }
        }
        Charge addonCharge = findCharge(projectId, normalizedCode);
        if (addonCharge == null) {
            throw new ResourceNotFoundException(
                    "Billable metric '" + normalizedCode + "' is not part of the user's active membership."
            );
        }
        return new ActiveMetricContext(membership, plan, addonCharge, addonCharge.getBillableMetric());
    }

    @Transactional(readOnly = true)
    public MembershipResponse describe(UUID projectId, UUID membershipId) {
        Membership membership = membershipRepository.findById(membershipId)
                .orElseThrow(() -> new ResourceNotFoundException("Membership not found: " + membershipId));
        if (!membership.getProjectId().equals(projectId)) {
            throw new ResourceNotFoundException("Membership not found: " + membershipId);
        }
        Plan plan = requirePlan(projectId, membership.getPlanId());
        User user = userRepository.getByIdAndProjectId(membership.getUserId(), projectId);
        return toResponse(membership, plan, user);
    }

    @Transactional
    public Membership applyAddon(UUID projectId, UUID userId, Plan addonPlan) {
        if (addonPlan.getCharges().isEmpty()) {
            throw new ValidationException("Add-on plan must include at least one charge.");
        }
        Membership membership = membershipRepository.findActiveForUpdate(projectId, userId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active membership found for user: " + userId
                ));
        ObjectNode meta = copyObject(membership.getMeta());
        ObjectNode usage = copyObject(membership.getUsage());
        for (Charge charge : addonPlan.getCharges()) {
            String metricCode = normalizeMetricCode(charge.getBillableMetric().getCode());
            switch (charge.getChargeModel()) {
                case FIXED -> {
                    JsonNode addedUnitsNode = charge.getProperties().get("units");
                    if (FixedChargeCalculator.isUnlimited(addedUnitsNode)) {
                        meta.set(metricCode, FixedChargeCalculator.unlimitedMeta());
                    } else {
                        BigDecimal addedUnits = addedUnitsNode == null || !addedUnitsNode.isNumber()
                                ? BigDecimal.ZERO
                                : addedUnitsNode.decimalValue();
                        if (addedUnits.signum() <= 0) {
                            throw new ValidationException(
                                    "FIXED add-on metric must grant positive units: " + metricCode
                            );
                        }
                        if (FixedChargeCalculator.isUnlimited(meta.get(metricCode))) {
                            meta.set(metricCode, FixedChargeCalculator.unlimitedMeta());
                        } else {
                            BigDecimal currentUnits = meta.has(metricCode) && meta.get(metricCode).isNumber()
                                    ? meta.get(metricCode).decimalValue()
                                    : BigDecimal.ZERO;
                            meta.set(
                                    metricCode,
                                    JsonNodeFactory.instance.numberNode(MoneyUtils.scale(currentUnits.add(addedUnits)))
                            );
                        }
                    }
                    if (!usage.has(metricCode)) {
                        usage.set(metricCode, JsonNodeFactory.instance.numberNode(MoneyUtils.zero()));
                    }
                }
                case BINARY -> {
                    JsonNode available = charge.getProperties().get("available");
                    if (available == null || !available.isBoolean() || !available.booleanValue()) {
                        throw new ValidationException(
                                "BINARY add-on metric must have available=true: " + metricCode
                        );
                    }
                    meta.set(metricCode, JsonNodeFactory.instance.booleanNode(true));
                }
                case VOLUME_BASED -> throw new ValidationException(
                        "VOLUME_BASED metrics cannot be purchased as add-ons."
                );
            }
        }
        membership.setMeta(meta);
        membership.setUsage(usage);
        return membershipRepository.save(membership);
    }

    @Transactional
    public MembershipResponse cancelSubscription(UUID projectId, String externalId, String rawCancellationMode) {
        CancellationMode cancellationMode = parseCancellationMode(rawCancellationMode);
        User user = userRepository.getByProjectIdAndExternalId(projectId, externalId);
        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, user.getId());
        Membership membership = activeMemberships.stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User has no active membership: " + externalId
                ));

        if (membership.getCanceledOn() != null) {
            throw new ConflictException("Membership is already canceled.");
        }
        LocalDate today = LocalDate.now(clock);
        membership.setCanceledOn(today);
        if (cancellationMode == CancellationMode.IMMEDIATE) {
            membership.setActive(false);
        }
        Membership saved = membershipRepository.save(membership);

        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("membershipId", saved.getId().toString());
        payload.put("userId", user.getId().toString());
        payload.put("externalId", user.getExternalId());
        payload.put("cancellationMode", cancellationMode.name());
        payload.put("canceledOn", saved.getCanceledOn().toString());
        payload.put("active", saved.isActive());
        webhookService.enqueue(projectId, WebhookEventType.MEMBERSHIP_CANCELED, payload);

        Plan plan = requirePlan(projectId, saved.getPlanId());
        return toResponse(saved, plan, user);
    }

    public MembershipResponse toResponse(Membership membership, Plan plan, User user) {
        LocalDate today = LocalDate.now(clock);
        LocalDate graceEnd = membership.getExpiryDate() == null
                ? null
                : membership.getExpiryDate().plusDays(plan.getDueDays());
        long remainingGraceDays = graceEnd == null
                ? 0
                : Math.max(0, ChronoUnit.DAYS.between(today, graceEnd));

        List<ChargeSummary> charges = plan.getCharges().stream()
                .map(charge -> new ChargeSummary(
                        charge.getId(),
                        charge.getBillableMetric().getCode(),
                        charge.getBillableMetric().getName(),
                        charge.getChargeModel(),
                        charge.getProperties(),
                        charge.getGracePercentage()
                ))
                .toList();

        return new MembershipResponse(
                membership.getId(),
                membership.getProjectId(),
                membership.getUserId(),
                user.getExternalId(),
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getPlanKind(),
                plan.getPaymentMode(),
                plan.getInterval(),
                plan.getIntervalCount(),
                plan.getTrialDays(),
                plan.getDueDays(),
                plan.getFixedCost(),
                plan.getCurrency(),
                charges,
                membership.getMembershipDate(),
                membership.getExpiryDate(),
                membership.getCanceledOn(),
                membership.isActive(),
                membership.getSortOrder(),
                membership.getCharge(),
                membership.getMeta(),
                membership.getUsage(),
                membership.getInvoiceId(),
                membership.getCurrency(),
                graceEnd,
                remainingGraceDays,
                membership.getCreatedAt(),
                membership.getUpdatedAt()
        );
    }

    @Transactional
    public int expireDueMemberships() {
        LocalDate today = LocalDate.now(clock);
        int expiredCount = 0;
        List<Membership> candidates = membershipRepository.findExpiredCandidates(today);
        for (Membership membership : candidates) {
            membership.setActive(false);
            if (membership.getCanceledOn() == null) {
                membership.setCanceledOn(today);
            }
            membershipRepository.save(membership);

            ObjectNode payload = JsonNodeFactory.instance.objectNode();
            payload.put("membershipId", membership.getId().toString());
            payload.put("userId", membership.getUserId().toString());
            payload.put("expiredOn", today.toString());
            payload.put("expiryDate", membership.getExpiryDate().toString());
            webhookService.enqueue(membership.getProjectId(), WebhookEventType.MEMBERSHIP_EXPIRED, payload);
            expiredCount++;
        }
        return expiredCount;
    }

    private void initializeMetaAndUsage(Membership membership, Plan plan, JsonNode previousUsage) {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        ObjectNode usage = JsonNodeFactory.instance.objectNode();
        for (Charge charge : plan.getCharges()) {
            String metricCode = charge.getBillableMetric().getCode();
            ChargeCalculator calculator = calculatorRegistry.require(charge.getChargeModel());
            meta.set(metricCode, calculator.initialMeta(charge.getProperties()));

            JsonNode previousUsageNode = previousUsage == null ? null : previousUsage.get(metricCode);
            BigDecimal previousUsageValue = previousUsageNode != null && previousUsageNode.isNumber()
                    ? previousUsageNode.decimalValue()
                    : null;
            Optional<BigDecimal> initialUsage = calculator.initialUsage(
                    previousUsageValue,
                    charge.getBillableMetric().isResetOnRenewal()
            );
            initialUsage.ifPresent(value -> usage.set(metricCode, JsonNodeFactory.instance.numberNode(value)));
        }
        membership.setMeta(meta);
        membership.setUsage(usage);
    }

    private LocalDate calculateExpiryDate(LocalDate startDate, Plan plan, boolean includeTrial) {
        PlanInterval interval = plan.getInterval();
        if (interval == null) {
            throw new ValidationException("Plan interval is required to activate a membership.");
        }
        LocalDate base = startDate;
        if (includeTrial && plan.getTrialDays() != null && plan.getTrialDays() > 0) {
            base = base.plusDays(plan.getTrialDays());
        }
        LocalDate expiryDate;
        switch (interval) {
            case WEEKLY:
                expiryDate = base.plusWeeks(plan.getIntervalCount());
                break;
            case MONTHLY:
                expiryDate = base.plusMonths(plan.getIntervalCount());
                break;
            case YEARLY:
                expiryDate = base.plusYears(plan.getIntervalCount());
                break;
            default:
                throw new ValidationException("Unsupported plan interval: " + interval);
        }
        return expiryDate;
    }

    private Plan requirePlan(UUID projectId, UUID planId) {
        return planRepository.findDetailedByIdAndProjectId(planId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));
    }

    private Charge findCharge(UUID projectId, String metricCode) {
        List<Charge> charges = chargeRepository.findAllByProjectIdAndMetricCode(projectId, metricCode);
        return charges.isEmpty() ? null : charges.getFirst();
    }

    private BigDecimal readUsedUnits(JsonNode usage, String metricCode) {
        JsonNode usedNode = usage == null || !usage.isObject() ? null : usage.get(metricCode);
        return usedNode != null && usedNode.isNumber()
                ? MoneyUtils.scale(usedNode.decimalValue())
                : MoneyUtils.zero();
    }

    private ObjectNode copyObject(JsonNode node) {
        if (node != null && node.isObject()) {
            return (ObjectNode) node.deepCopy();
        }
        return JsonNodeFactory.instance.objectNode();
    }

    private String normalizeMetricCode(String metricCode) {
        return metricCode == null ? "" : metricCode.trim().toUpperCase(Locale.ROOT);
    }

    private CancellationMode parseCancellationMode(String rawMode) {
        if (!StringUtils.hasText(rawMode)) {
            throw new ValidationException("cancellationMode is required (IMMEDIATE or END_OF_CYCLE).");
        }
        try {
            return CancellationMode.valueOf(rawMode.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ValidationException("cancellationMode must be IMMEDIATE or END_OF_CYCLE.");
        }
    }

    public record ActiveMetricContext(
            Membership membership,
            Plan plan,
            Charge charge,
            BillableMetric billableMetric
    ) {
    }
}
