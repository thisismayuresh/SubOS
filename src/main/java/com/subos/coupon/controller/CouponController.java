package com.subos.coupon.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.subos.checkout.dto.CheckoutDtos.PricingQuote;
import com.subos.checkout.service.PricingService;
import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.coupon.dto.CouponDtos.CouponResponse;
import com.subos.coupon.dto.CouponDtos.CouponStatusRequest;
import com.subos.coupon.dto.CouponDtos.CouponValidationResponse;
import com.subos.coupon.dto.CouponDtos.CreateCouponRequest;
import com.subos.coupon.dto.CouponDtos.UpdateCouponRequest;

import jakarta.validation.Valid;
import com.subos.coupon.enums.CouponType;
import com.subos.coupon.service.CouponService;

@AuthenticatedApi
@RestController
@RequestMapping("/coupons")
public class CouponController {

    private final CouponService couponService;
    private final PricingService pricingService;

    public CouponController(CouponService couponService, PricingService pricingService) {
        this.couponService = couponService;
        this.pricingService = pricingService;
    }

    @PostMapping
    public ResponseEntity<CouponResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateCouponRequest request
    ) {
        CouponResponse response = couponService.create(principal.projectId(), request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/coupons/{code}")
                        .buildAndExpand(response.code())
                        .toUri())
                .body(response);
    }

    @GetMapping
    public PageResponse<CouponResponse> list(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) CouponType type,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return couponService.list(principal.projectId(), search, type, active, offset, limit);
    }

    @GetMapping("/{code}")
    public CouponResponse get(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String code
    ) {
        return couponService.get(principal.projectId(), code);
    }

    @PutMapping("/{code}")
    public CouponResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String code,
            @Valid @RequestBody UpdateCouponRequest request
    ) {
        return couponService.update(principal.projectId(), code, request);
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String code
    ) {
        couponService.delete(principal.projectId(), code);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{code}/status")
    public CouponResponse updateStatus(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String code,
            @Valid @RequestBody CouponStatusRequest request
    ) {
        return couponService.updateStatus(principal.projectId(), code, request);
    }

    @GetMapping("/{code}/apply/{externalId}/plan/{planCode}")
    public CouponValidationResponse apply(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String code,
            @PathVariable String externalId,
            @PathVariable String planCode
    ) {
        PricingQuote quote = pricingService.quote(
                principal.projectId(),
                externalId,
                planCode,
                code
        );
        CouponResponse coupon = couponService.get(principal.projectId(), code);
        return new CouponValidationResponse(
                coupon.id(),
                coupon.code(),
                coupon.type(),
                quote.discountAmount(),
                quote.totalAmount(),
                coupon.currency()
        );
    }
}
