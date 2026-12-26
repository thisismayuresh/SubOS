package com.subos.checkout.service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.checkout.dto.CheckoutDtos.PricingQuote;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.common.util.MoneyUtils;
import com.subos.coupon.service.CouponService;
import com.subos.coupon.service.CouponService.AppliedCoupon;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;
import com.subos.entity.Plan;
import com.subos.plans.repository.PlanRepository;
import com.subos.tax.dto.TaxDtos.TaxCalculation;
import com.subos.tax.service.TaxService;

@Service
public class PricingService {

    private final PlanRepository planRepository;
    private final UserRepository userRepository;
    private final CouponService couponService;
    private final TaxService taxService;

    public PricingService(
            PlanRepository planRepository,
            UserRepository userRepository,
            CouponService couponService,
            TaxService taxService
    ) {
        this.planRepository = planRepository;
        this.userRepository = userRepository;
        this.couponService = couponService;
        this.taxService = taxService;
    }

    @Transactional(readOnly = true)
    public Plan resolvePlan(UUID projectId, String planIdOrCode) {
        if (!StringUtils.hasText(planIdOrCode)) {
            throw new ResourceNotFoundException("Plan not found: " + planIdOrCode);
        }
        String identifier = planIdOrCode.trim();
        try {
            UUID planId = UUID.fromString(identifier);
            return planRepository.findDetailedByIdAndProjectId(planId, projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + identifier));
        } catch (IllegalArgumentException ignored) {
            return planRepository.findDetailedByProjectIdAndCode(projectId, identifier)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + identifier));
        }
    }

    @Transactional(readOnly = true)
    public PricingQuote quote(
            UUID projectId,
            String externalUserId,
            String planIdOrCode,
            String couponCode
    ) {
        User user = userRepository.getByProjectIdAndExternalId(projectId, externalUserId);
        Plan plan = resolvePlan(projectId, planIdOrCode);
        return buildQuote(projectId, user.getId(), plan, couponCode, false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PricingQuote quoteForPurchase(UUID projectId, UUID userId, Plan plan, String couponCode) {
        return buildQuote(projectId, userId, plan, couponCode, true);
    }

    private PricingQuote buildQuote(
            UUID projectId,
            UUID userId,
            Plan plan,
            String couponCode,
            boolean lockForPurchase
    ) {
        BigDecimal subtotal = MoneyUtils.scale(plan.getFixedCost());
        AppliedCoupon appliedCoupon = null;
        if (StringUtils.hasText(couponCode)) {
            appliedCoupon = couponService.validateForPricing(
                    projectId,
                    userId,
                    couponCode,
                    plan.getCurrency(),
                    subtotal,
                    lockForPurchase
            );
        }

        BigDecimal discount = appliedCoupon == null
                ? MoneyUtils.zero()
                : MoneyUtils.scale(appliedCoupon.discountAmount());
        BigDecimal taxable = MoneyUtils.scale(subtotal.subtract(discount));
        TaxCalculation tax = taxService.calculate(projectId, plan.getCurrency(), taxable);
        BigDecimal total = MoneyUtils.scale(taxable.add(tax.amount()));

        return new PricingQuote(
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getCurrency(),
                subtotal,
                discount,
                taxable,
                tax.percentage(),
                tax.label(),
                MoneyUtils.scale(tax.amount()),
                total,
                appliedCoupon == null ? null : appliedCoupon.coupon().getId(),
                appliedCoupon == null ? null : appliedCoupon.coupon().getCode()
        );
    }
}
