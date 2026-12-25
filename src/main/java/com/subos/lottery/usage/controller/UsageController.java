package com.subos.lottery.usage.controller;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;

import jakarta.validation.Valid;
import com.subos.lottery.usage.service.UsageService;

@RestController
@RequestMapping(ApiPaths.V1)
public class UsageController {

    private final UsageService usageService;

    public UsageController(UsageService usageService) {
        this.usageService = usageService;
    }

    @PostMapping("/events")
    public ResponseEntity<UsageEventResponse> createEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateUsageEventRequest request
    ) {
        UsageEventResponse response = usageService.recordUsage(principal.projectId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/events/add")
    public ResponseEntity<UsageEventResponse> addEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody AddUsageEventRequest request
    ) {
        UsageEventResponse response = usageService.addUsage(principal.projectId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/events/reset")
    public UsageEventResponse resetEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody ResetUsageEventRequest request
    ) {
        return usageService.resetUsage(principal.projectId(), request);
    }

    @GetMapping("/usage/check")
    public UsageCheckResponse checkUsage(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam String externalId,
            @RequestParam String billableMetricCode,
            @RequestParam(required = false) BigDecimal units
    ) {
        return usageService.checkUsage(principal.projectId(), externalId, billableMetricCode, units);
    }
}
