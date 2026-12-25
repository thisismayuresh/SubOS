package com.subos.lottery.plans.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.lottery.billablemetric.entity.BillableMetric;
import com.subos.lottery.billablemetric.repository.BillableMetricRepository;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculator;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.plans.dto.PlanDtos.ChargeRequest;
import com.subos.lottery.plans.dto.PlanDtos.ChargeResponse;
import com.subos.lottery.plans.dto.PlanDtos.CreatePlanRequest;
import com.subos.lottery.plans.dto.PlanDtos.PlanResponse;
import com.subos.lottery.plans.dto.PlanDtos.UpdatePlanRequest;
import com.subos.lottery.plans.entity.Charge;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.plans.enums.PaymentMode;
import com.subos.lottery.plans.enums.PlanInterval;
import com.subos.lottery.plans.enums.PlanKind;
import com.subos.lottery.plans.repository.PlanRepository;

@Service
public class PlanService {

    private final PlanRepository planRepository;
    private final BillableMetricRepository billableMetricRepository;
    private final ChargeCalculatorRegistry calculatorRegistry;
    private final MembershipRepository membershipRepository;

    public PlanService(
            PlanRepository planRepository,
            BillableMetricRepository billableMetricRepository,
            ChargeCalculatorRegistry calculatorRegistry,
            MembershipRepository membershipRepository
    ) {
        this.planRepository = planRepository;
        this.billableMetricRepository = billableMetricRepository;
        this.calculatorRegistry = calculatorRegistry;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public PlanResponse create(UUID projectId, CreatePlanRequest request) {
        String normalizedCode = normalizeText(request.code(), "Plan code");
        if (planRepository.existsByProjectIdAndCode(projectId, normalizedCode)) {
            throw new ConflictException("Plan code already exists: " + normalizedCode);
        }

        validatePlanSettings(request.paymentMode(), request.interval(), request.fixedCost(),
                request.intervalCount(), request.trialDays(), request.dueDays(), request.entriesPerPurchase());

        Plan plan = new Plan();
        plan.setProjectId(projectId);
        plan.setName(normalizeText(request.name(), "Plan name"));
        plan.setCode(normalizedCode);
        plan.setCurrency(normalizeCurrency(request.currency()));
        plan.setFixedCost(MoneyUtils.scale(request.fixedCost()));
        plan.setPaymentMode(request.paymentMode());
        plan.setInterval(request.interval());
        plan.setIntervalCount(request.intervalCount() == null ? 1 : request.intervalCount());
        plan.setTrialDays(request.trialDays());
        plan.setDueDays(request.dueDays() == null ? 0 : request.dueDays());
        plan.setSuccessRedirectUrl(trimToNull(request.successRedirectUrl()));
        plan.setDefault(Boolean.TRUE.equals(request.isDefault()));
        plan.setSortOrder((int) planRepository.countByProjectId(projectId));
        plan.setPlanKind(request.planKind() == null ? PlanKind.MEMBERSHIP : request.planKind());
        plan.setEntriesPerPurchase(request.entriesPerPurchase() == null ? 0 : request.entriesPerPurchase());
        plan.setMeta(request.meta() == null ? JsonNodeFactory.instance.objectNode() : request.meta().deepCopy());

        attachNewCharges(projectId, plan, request.charges());

        if (plan.isDefault()) {
            planRepository.clearDefaultFlags(projectId);
        }

        Plan savedPlan = planRepository.save(plan);
        return PlanResponse.from(planRepository.findDetailedByIdAndProjectId(savedPlan.getId(), projectId)
                .orElse(savedPlan));
    }

    @Transactional(readOnly = true)
    public List<PlanResponse> list(UUID projectId) {
        return planRepository.findAllByProjectIdOrderBySortOrderAsc(projectId)
                .stream()
                .map(PlanResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PlanResponse get(UUID projectId, String planIdOrCode) {
        return PlanResponse.from(requirePlan(projectId, planIdOrCode));
    }

    @Transactional
    public PlanResponse update(UUID projectId, UUID planId, UpdatePlanRequest request) {
        Plan plan = planRepository.findDetailedByIdAndProjectId(planId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));

        applyScalarUpdates(projectId, plan, request);
        applyChargeRemovals(plan, request.removeBillableMetricIds());
        applyChargeUpserts(projectId, plan, request.updateCharges());

        Plan savedPlan = planRepository.save(plan);
        return PlanResponse.from(savedPlan);
    }

    @Transactional
    public void delete(UUID projectId, UUID planId) {
        Plan plan = planRepository.findDetailedByIdAndProjectId(planId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));
        if (plan.isDefault()) {
            throw new ConflictException("The default plan cannot be deleted.");
        }
        if (membershipRepository.existsByPlanId(planId)) {
            throw new ConflictException("Plan cannot be deleted because memberships reference it.");
        }
        planRepository.delete(plan);
    }

    @Transactional(readOnly = true)
    public Plan requirePlan(UUID projectId, String planIdOrCode) {
        try {
            UUID planId = UUID.fromString(planIdOrCode);
            return planRepository.findDetailedByIdAndProjectId(planId, projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));
        } catch (IllegalArgumentException ignored) {
            return planRepository.findDetailedByProjectIdAndCode(projectId, planIdOrCode)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planIdOrCode));
        }
    }

    @Transactional(readOnly = true)
    public Plan requirePlanById(UUID projectId, UUID planId) {
        return planRepository.findDetailedByIdAndProjectId(planId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));
    }

    private void applyScalarUpdates(UUID projectId, Plan plan, UpdatePlanRequest request) {
        if (request.code() != null) {
            String normalizedCode = normalizeText(request.code(), "Plan code");
            if (planRepository.existsByProjectIdAndCodeAndIdNot(projectId, normalizedCode, plan.getId())) {
                throw new ConflictException("Plan code already exists: " + normalizedCode);
            }
            plan.setCode(normalizedCode);
        }
        if (request.name() != null) {
            plan.setName(normalizeText(request.name(), "Plan name"));
        }
        if (request.currency() != null) {
            plan.setCurrency(normalizeCurrency(request.currency()));
        }
        if (request.fixedCost() != null) {
            plan.setFixedCost(MoneyUtils.scale(request.fixedCost()));
        }
        if (request.paymentMode() != null) {
            plan.setPaymentMode(request.paymentMode());
        }
        if (request.interval() != null) {
            plan.setInterval(request.interval());
        }
        if (request.intervalCount() != null) {
            plan.setIntervalCount(request.intervalCount());
        }
        if (request.trialDays() != null) {
            plan.setTrialDays(request.trialDays());
        }
        if (request.dueDays() != null) {
            plan.setDueDays(request.dueDays());
        }
        if (request.successRedirectUrl() != null) {
            plan.setSuccessRedirectUrl(trimToNull(request.successRedirectUrl()));
        }
        if (request.sortOrder() != null) {
            plan.setSortOrder(request.sortOrder());
        }
        if (request.planKind() != null) {
            plan.setPlanKind(request.planKind());
        }
        if (request.entriesPerPurchase() != null) {
            plan.setEntriesPerPurchase(request.entriesPerPurchase());
        }
        if (request.meta() != null) {
            plan.setMeta(request.meta().deepCopy());
        }
        if (request.isDefault() != null) {
            if (request.isDefault()) {
                planRepository.clearDefaultFlagsExcept(projectId, plan.getId());
                plan.setDefault(true);
            } else {
                plan.setDefault(false);
            }
        }

        validatePlanSettings(
                plan.getPaymentMode(),
                plan.getInterval(),
                plan.getFixedCost(),
                plan.getIntervalCount(),
                plan.getTrialDays(),
                plan.getDueDays(),
                plan.getEntriesPerPurchase()
        );
    }

    private void applyChargeRemovals(Plan plan, List<UUID> billableMetricIdsToRemove) {
        if (billableMetricIdsToRemove == null || billableMetricIdsToRemove.isEmpty()) {
            return;
        }
        Set<UUID> removeIds = new HashSet<>(billableMetricIdsToRemove);
        List<Charge> chargesToRemove = new ArrayList<>();
        for (Charge charge : plan.getCharges()) {
            if (removeIds.contains(charge.getBillableMetric().getId())) {
                chargesToRemove.add(charge);
            }
        }
        for (Charge charge : chargesToRemove) {
            plan.removeCharge(charge);
        }
    }

    private void applyChargeUpserts(UUID projectId, Plan plan, List<ChargeRequest> chargeRequests) {
        if (chargeRequests == null || chargeRequests.isEmpty()) {
            return;
        }

        Map<UUID, Charge> existingCharges = new LinkedHashMap<>();
        for (Charge charge : plan.getCharges()) {
            existingCharges.put(charge.getBillableMetric().getId(), charge);
        }

        Set<UUID> seenMetricIds = new HashSet<>();
        for (ChargeRequest chargeRequest : chargeRequests) {
            UUID metricId = chargeRequest.billableMetricId();
            if (!seenMetricIds.add(metricId)) {
                throw new ValidationException("Multiple charges with the same billable metric are not allowed.");
            }

            BillableMetric metric = billableMetricRepository.findByIdAndProjectId(metricId, projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Billable metric not found: " + metricId));
            ChargeCalculator calculator = calculatorRegistry.require(chargeRequest.chargeModel());
            JsonNode normalizedProperties = calculator.normalizeProperties(chargeRequest.properties());
            BigDecimal gracePercentage = MoneyUtils.scale(
                    chargeRequest.gracePercentage() == null ? BigDecimal.ZERO : chargeRequest.gracePercentage()
            );

            Charge existingCharge = existingCharges.get(metricId);
            if (existingCharge != null) {
                existingCharge.setChargeModel(chargeRequest.chargeModel());
                existingCharge.setProperties(normalizedProperties);
                existingCharge.setGracePercentage(gracePercentage);
            } else {
                Charge newCharge = new Charge();
                newCharge.setBillableMetric(metric);
                newCharge.setChargeModel(chargeRequest.chargeModel());
                newCharge.setProperties(normalizedProperties);
                newCharge.setGracePercentage(gracePercentage);
                plan.addCharge(newCharge);
            }
        }
    }

    private void attachNewCharges(UUID projectId, Plan plan, List<ChargeRequest> chargeRequests) {
        if (chargeRequests == null) {
            throw new ValidationException("charges must be provided, even if empty.");
        }
        Set<UUID> seenMetricIds = new HashSet<>();
        for (ChargeRequest chargeRequest : chargeRequests) {
            if (!seenMetricIds.add(chargeRequest.billableMetricId())) {
                throw new ValidationException("Multiple charges with the same billable metric are not allowed.");
            }
            BillableMetric metric = billableMetricRepository
                    .findByIdAndProjectId(chargeRequest.billableMetricId(), projectId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Billable metric not found: " + chargeRequest.billableMetricId()
                    ));
            ChargeCalculator calculator = calculatorRegistry.require(chargeRequest.chargeModel());
            JsonNode normalizedProperties = calculator.normalizeProperties(chargeRequest.properties());
            BigDecimal gracePercentage = MoneyUtils.scale(
                    chargeRequest.gracePercentage() == null ? BigDecimal.ZERO : chargeRequest.gracePercentage()
            );

            Charge charge = new Charge();
            charge.setBillableMetric(metric);
            charge.setChargeModel(chargeRequest.chargeModel());
            charge.setProperties(normalizedProperties);
            charge.setGracePercentage(gracePercentage);
            plan.addCharge(charge);
        }
    }

    private void validatePlanSettings(
            PaymentMode paymentMode,
            PlanInterval interval,
            BigDecimal fixedCost,
            int intervalCount,
            Integer trialDays,
            int dueDays,
            int entriesPerPurchase
    ) {
        if (interval == null) {
            throw new ValidationException("Plan interval is required (WEEKLY, MONTHLY or YEARLY).");
        }
        if (fixedCost == null || fixedCost.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Plan fixedCost must be zero or greater.");
        }
        if (intervalCount < 1) {
            throw new ValidationException("Plan intervalCount must be at least 1.");
        }
        if (trialDays != null && trialDays < 0) {
            throw new ValidationException("Plan trialDays must be zero or greater.");
        }
        if (dueDays < 0) {
            throw new ValidationException("Plan dueDays must be zero or greater.");
        }
        if (entriesPerPurchase < 0) {
            throw new ValidationException("Plan entriesPerPurchase must be zero or greater.");
        }
        if (paymentMode == null) {
            throw new ValidationException("Plan paymentMode is required.");
        }
    }

    private String normalizeText(String value, String label) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(label + " must not be blank.");
        }
        return value.trim();
    }

    private String normalizeCurrency(String currency) {
        if (!StringUtils.hasText(currency) || currency.trim().length() != 3) {
            throw new ValidationException("Plan currency must be a 3-letter ISO code.");
        }
        return currency.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
