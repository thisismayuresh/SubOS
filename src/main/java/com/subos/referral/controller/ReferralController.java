package com.subos.referral.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.referral.dto.ReferralDtos.ApplyReferralRequest;
import com.subos.referral.dto.ReferralDtos.ReferralResponse;

import jakarta.validation.Valid;
import com.subos.referral.service.ReferralService;

@AuthenticatedApi
@RestController
public class ReferralController {

    private final ReferralService referralService;

    public ReferralController(ReferralService referralService) {
        this.referralService = referralService;
    }

    @PostMapping("/referrals/apply")
    public ReferralResponse applyReferral(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody ApplyReferralRequest request
    ) {
        return referralService.applyReferralByExternalId(principal.projectId(), request);
    }

    @GetMapping("/customers/{externalId}/referrals")
    public PageResponse<ReferralResponse> listReferrals(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return referralService.listReferrals(principal.projectId(), externalId, offset, limit);
    }
}
