package com.subos.lottery.referral.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.referral.dto.ReferralDtos.ApplyReferralRequest;
import com.subos.lottery.referral.dto.ReferralDtos.ReferralResponse;

import jakarta.validation.Valid;
import com.subos.lottery.referral.service.ReferralService;

@RestController
@RequestMapping(ApiPaths.V1)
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
