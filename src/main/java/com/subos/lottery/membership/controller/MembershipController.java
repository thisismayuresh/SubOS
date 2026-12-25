package com.subos.lottery.membership.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.membership.dto.MembershipDtos.BulkCancelItem;
import com.subos.lottery.membership.dto.MembershipDtos.BulkCancelRequest;
import com.subos.lottery.membership.dto.MembershipDtos.CustomerMetricsResponse;
import com.subos.lottery.membership.dto.MembershipDtos.MembershipResponse;

import jakarta.validation.Valid;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.SubscriptionBulkService;

@RestController
@RequestMapping(ApiPaths.V1 + "/subscriptions")
public class MembershipController {

    private final MembershipService membershipService;
    private final SubscriptionBulkService bulkService;

    public MembershipController(
            MembershipService membershipService,
            SubscriptionBulkService bulkService
    ) {
        this.membershipService = membershipService;
        this.bulkService = bulkService;
    }

    @GetMapping("/{externalId}")
    public MembershipResponse getActiveSubscription(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        return membershipService.getActiveSubscription(principal.projectId(), externalId);
    }

    @GetMapping("/{externalId}/metrics")
    public CustomerMetricsResponse getMetrics(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        return membershipService.getCustomerMetrics(principal.projectId(), externalId);
    }

    @DeleteMapping("/{externalId}")
    public MembershipResponse cancelSubscription(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam String cancellationMode
    ) {
        return membershipService.cancelSubscription(principal.projectId(), externalId, cancellationMode);
    }

    @PostMapping("/bulk-cancellation")
    public List<BulkCancelItem> bulkCancel(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody BulkCancelRequest request
    ) {
        return bulkService.bulkCancelImmediate(principal.projectId(), request.externalIds());
    }
}
