package com.subos.lottery.checkout.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.checkout.dto.CheckoutDtos.PlanPurchaseResponse;
import com.subos.lottery.checkout.dto.CheckoutDtos.PricingQuote;
import com.subos.lottery.checkout.dto.CheckoutDtos.PurchasePlanRequest;
import com.subos.lottery.common.security.ApiPrincipal;

import jakarta.validation.Valid;
import com.subos.lottery.checkout.service.PlanPurchaseService;
import com.subos.lottery.checkout.service.PricingService;

@RestController
@RequestMapping(ApiPaths.V1)
public class CheckoutController {

    private final PricingService pricingService;
    private final PlanPurchaseService planPurchaseService;

    public CheckoutController(PricingService pricingService, PlanPurchaseService planPurchaseService) {
        this.pricingService = pricingService;
        this.planPurchaseService = planPurchaseService;
    }

    @PostMapping("/plans/{planIdOrCode}/buy/{externalCustomerId}")
    public ResponseEntity<PlanPurchaseResponse> purchasePlan(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String planIdOrCode,
            @PathVariable String externalCustomerId,
            @RequestParam(required = false) String couponCode,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody(required = false) PurchasePlanRequest request
    ) {
        String resolvedCouponCode = couponCode != null
                ? couponCode
                : (request == null ? null : request.couponCode());
        PlanPurchaseResponse response = planPurchaseService.purchase(
                principal.projectId(),
                externalCustomerId,
                planIdOrCode,
                resolvedCouponCode,
                idempotencyKey
        );
        HttpStatus status = response.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/checkout/quote")
    public PricingQuote quote(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam String planIdOrCode,
            @RequestParam String externalCustomerId,
            @RequestParam(required = false) String couponCode
    ) {
        return pricingService.quote(
                principal.projectId(),
                externalCustomerId,
                planIdOrCode,
                couponCode
        );
    }

    @GetMapping("/checkout/info/{planCode}/{externalCustomerId}")
    public PricingQuote checkoutInfo(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String planCode,
            @PathVariable String externalCustomerId,
            @RequestParam(required = false) String couponCode
    ) {
        return pricingService.quote(
                principal.projectId(),
                externalCustomerId,
                planCode,
                couponCode
        );
    }
}
