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
import com.subos.entity.Customer;
import com.subos.customer.repository.CustomerRepository;
import com.subos.entity.Plan;
import com.subos.plans.repository.PlanRepository;
import com.subos.tax.dto.TaxDtos.TaxCalculation;
import com.subos.tax.service.TaxService;

@Service
public class PricingService {

    private final PlanRepository planRepository;
    private final CustomerRepository customerRepository;
    private final CouponService couponService;
    private final TaxService taxService;

    public PricingService(
            PlanRepository planRepository,
            CustomerRepository customerRepository,
            CouponService couponService,
            TaxService taxService
    ) {
        this.planRepository = planRepository;
        this.customerRepository = customerRepository;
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
            String externalCustomerId,
            String planIdOrCode,
            String couponCode
    ) {
        Customer customer = customerRepository.getByProjectIdAndExternalId(projectId, externalCustomerId);
        Plan plan = resolvePlan(projectId, planIdOrCode);
        return buildQuote(projectId, customer.getId(), plan, couponCode, false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PricingQuote quoteForPurchase(UUID projectId, UUID customerId, Plan plan, String couponCode) {
        return buildQuote(projectId, customerId, plan, couponCode, true);
    }

    private PricingQuote buildQuote(
            UUID projectId,
            UUID customerId,
            Plan plan,
            String couponCode,
            boolean lockForPurchase
    ) {
        BigDecimal subtotal = MoneyUtils.scale(plan.getFixedCost());
        AppliedCoupon appliedCoupon = null;
        if (StringUtils.hasText(couponCode)) {
            appliedCoupon = couponService.validateForPricing(
                    projectId,
                    customerId,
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
