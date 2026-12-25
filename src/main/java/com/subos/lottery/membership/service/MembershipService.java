package com.subos.lottery.membership.service;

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
import com.subos.lottery.billablemetric.entity.BillableMetric;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.billablemetric.service.charge.BinaryChargeCalculator;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculator;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.membership.dto.MembershipDtos.ChargeSummary;
import com.subos.lottery.membership.dto.MembershipDtos.CustomerMetricsResponse;
import com.subos.lottery.membership.dto.MembershipDtos.MembershipResponse;
import com.subos.lottery.plans.entity.Charge;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.plans.enums.PlanInterval;
import com.subos.lottery.plans.repository.PlanRepository;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;
import com.subos.lottery.membership.entity.Membership;
import com.subos.lottery.membership.enums.CancellationMode;
import com.subos.lottery.membership.repository.MembershipRepository;

@Service
public class MembershipService {

    private final MembershipRepository membershipRepository;
    private final PlanRepository planRepository;
    private final CustomerRepository customerRepository;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final WebhookService webhookService;
    private final Clock clock;

    public MembershipService(
            MembershipRepository membershipRepository,
            PlanRepository planRepository,
            CustomerRepository customerRepository,
            ChargeCalculatorRegistry calculatorRegistry,
            WebhookService webhookService,
            Clock clock
    ) {
        this.membershipRepository = membershipRepository;
        this.planRepository = planRepository;
        this.customerRepository = customerRepository;
        this.calculatorRegistry = calculatorRegistry;
        this.webhookService = webhookService;
        this.clock = clock;
    }

    @Transactional
    public Membership activateMembership(UUID projectId, UUID customerId, Plan plan, String invoiceId) {
        LocalDate today = LocalDate.now(clock);
        List<Membership> currentlyActive = membershipRepository.findActiveForUpdate(projectId, customerId);
        for (Membership activeMembership : currentlyActive) {
            activeMembership.setActive(false);
            if (activeMembership.getCanceledOn() == null) {
                activeMembership.setCanceledOn(today);
            }
        }

        Membership previousMembership = membershipRepository
                .findFirstByProjectIdAndCustomerIdOrderBySortOrderDesc(projectId, customerId)
                .orElse(null);
        int nextSortOrder = previousMembership == null ? 1 : previousMembership.getSortOrder() + 1;

        Membership membership = new Membership();
        membership.setProjectId(projectId);
        membership.setCustomerId(customerId);
        membership.setPlanId(plan.getId());
        membership.setSubscriptionId("wallet-" + UUID.randomUUID());
        membership.setMembershipDate(today);
        membership.setExpiryDate(calculateExpiryDate(today, plan, true));
        membership.setActive(true);
        membership.setSortOrder(nextSortOrder);
        membership.setCharge(MoneyUtils.zero());
        membership.setInvoiceId(invoiceId);
        membership.setCurrency(plan.getCurrency());
        membership.setTicketEntries(plan.getEntriesPerPurchase());
        initializeMetaAndUsage(
                membership,
                plan,
                previousMembership == null ? null : previousMembership.getUsage()
        );

        Membership saved = membershipRepository.save(membership);

        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("membershipId", saved.getId().toString());
        payload.put("customerId", customerId.toString());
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
        Customer customer = requireCustomer(projectId, externalId);
        Membership membership = membershipRepository
                .findFirstByProjectIdAndCustomerIdAndActiveTrueOrderBySortOrderDesc(projectId, customer.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active membership found for customer: " + externalId
                ));
        Plan plan = requirePlan(membership.getProjectId(), membership.getPlanId());
        return toResponse(membership, plan, customer);
    }

    @Transactional(readOnly = true)
    public CustomerMetricsResponse getCustomerMetrics(UUID projectId, String externalId) {
        Customer customer = requireCustomer(projectId, externalId);
        Membership membership = membershipRepository
                .findFirstByProjectIdAndCustomerIdAndActiveTrueOrderBySortOrderDesc(projectId, customer.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active membership found for customer: " + externalId
                ));
        Plan plan = requirePlan(projectId, membership.getPlanId());
        Map<String, Object> metrics = new LinkedHashMap<>();
        for (Charge charge : plan.getCharges()) {
            String metricCode = charge.getBillableMetric().getCode();
            JsonNode metaValue = membership.getMeta().get(metricCode);
            switch (charge.getChargeModel()) {
                case BINARY -> metrics.put(metricCode, metaValue != null && metaValue.isBoolean() && metaValue.booleanValue());
                case FIXED -> {
                    BigDecimal available = charge.getProperties().path("units").decimalValue();
                    BigDecimal remaining = metaValue != null && metaValue.isNumber()
                            ? metaValue.decimalValue()
                            : available;
                    Map<String, Object> fixed = new LinkedHashMap<>();
                    fixed.put("available", available);
                    fixed.put("remaining", remaining);
                    metrics.put(metricCode, fixed);
                }
                case VOLUME_BASED -> {
                    BigDecimal used = membership.getUsage().path(metricCode).isNumber()
                            ? membership.getUsage().path(metricCode).decimalValue()
                            : MoneyUtils.zero();
                    Map<String, Object> volume = new LinkedHashMap<>();
                    volume.put("used", used);
                    volume.put("properties", metaValue);
                    metrics.put(metricCode, volume);
                }
            }
        }
        return new CustomerMetricsResponse(
                plan.getName(),
                plan.getCode(),
                membership.getCharge(),
                metrics
        );
    }

    @Transactional(readOnly = true)
    public ActiveMetricContext requireActiveMetricContext(UUID projectId, UUID customerId, String metricCode) {
        Membership membership = membershipRepository
                .findFirstByProjectIdAndCustomerIdAndActiveTrueOrderBySortOrderDesc(projectId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("No active membership found for customer."));
        Plan plan = requirePlan(projectId, membership.getPlanId());
        for (Charge charge : plan.getCharges()) {
            if (charge.getBillableMetric().getCode().equals(metricCode)) {
                return new ActiveMetricContext(membership, plan, charge, charge.getBillableMetric());
            }
        }
        throw new ResourceNotFoundException(
                "Billable metric '" + metricCode + "' is not part of the customer's active membership."
        );
    }

    @Transactional(readOnly = true)
    public MembershipResponse describe(UUID projectId, UUID membershipId) {
        Membership membership = membershipRepository.findById(membershipId)
                .orElseThrow(() -> new ResourceNotFoundException("Membership not found: " + membershipId));
        if (!membership.getProjectId().equals(projectId)) {
            throw new ResourceNotFoundException("Membership not found: " + membershipId);
        }
        Plan plan = requirePlan(projectId, membership.getPlanId());
        Customer customer = customerRepository.findByIdAndProjectId(membership.getCustomerId(), projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found: " + membership.getCustomerId()
                ));
        return toResponse(membership, plan, customer);
    }

    @Transactional
    public MembershipResponse cancelSubscription(UUID projectId, String externalId, String rawCancellationMode) {
        CancellationMode cancellationMode = parseCancellationMode(rawCancellationMode);
        Customer customer = requireCustomer(projectId, externalId);
        List<Membership> activeMemberships = membershipRepository.findActiveForUpdate(projectId, customer.getId());
        Membership membership = activeMemberships.stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer has no active membership: " + externalId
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
        payload.put("customerId", customer.getId().toString());
        payload.put("externalId", customer.getExternalId());
        payload.put("cancellationMode", cancellationMode.name());
        payload.put("canceledOn", saved.getCanceledOn().toString());
        payload.put("active", saved.isActive());
        webhookService.enqueue(projectId, WebhookEventType.MEMBERSHIP_CANCELED, payload);

        Plan plan = requirePlan(projectId, saved.getPlanId());
        return toResponse(saved, plan, customer);
    }

    public MembershipResponse toResponse(Membership membership, Plan plan, Customer customer) {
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
                membership.getCustomerId(),
                customer.getExternalId(),
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getPlanKind(),
                plan.getPaymentMode(),
                plan.getInterval(),
                plan.getIntervalCount(),
                plan.getTrialDays(),
                plan.getDueDays(),
                plan.getEntriesPerPurchase(),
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
                membership.getTicketEntries(),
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
            payload.put("customerId", membership.getCustomerId().toString());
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

    private Customer requireCustomer(UUID projectId, String externalId) {
        return customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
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
