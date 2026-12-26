package com.subos.usage.controller;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.usage.dto.UsageDtos.UsageEventResponse;

import jakarta.validation.Valid;
import com.subos.usage.usecase.AddCreditUnit;
import com.subos.usage.usecase.CheckUserUsageEvent;
import com.subos.usage.usecase.CreateUsageEvent;
import com.subos.usage.usecase.ResetUsageEvent;

@AuthenticatedApi
@RestController
public class UsageController {

    private final CreateUsageEvent createUsageEvent;
    private final AddCreditUnit addCreditUnit;
    private final ResetUsageEvent resetUsageEvent;
    private final CheckUserUsageEvent checkUserUsageEvent;

    public UsageController(
            CreateUsageEvent createUsageEvent,
            AddCreditUnit addCreditUnit,
            ResetUsageEvent resetUsageEvent,
            CheckUserUsageEvent checkUserUsageEvent
    ) {
        this.createUsageEvent = createUsageEvent;
        this.addCreditUnit = addCreditUnit;
        this.resetUsageEvent = resetUsageEvent;
        this.checkUserUsageEvent = checkUserUsageEvent;
    }

    @PostMapping("/events")
    public ResponseEntity<UsageEventResponse> createEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateUsageEventRequest request
    ) {
        UsageEventResponse response = createUsageEvent.execute(principal.projectId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/events/add")
    public ResponseEntity<UsageEventResponse> addEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody AddUsageEventRequest request
    ) {
        UsageEventResponse response = addCreditUnit.execute(principal.projectId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/events/reset")
    public UsageEventResponse resetEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody ResetUsageEventRequest request
    ) {
        return resetUsageEvent.execute(principal.projectId(), request);
    }

    @GetMapping("/usage/check")
    public UsageCheckResponse checkUsage(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam String externalId,
            @RequestParam String billableMetricCode,
            @RequestParam(required = false) BigDecimal units
    ) {
        return checkUserUsageEvent.execute(principal.projectId(), externalId, billableMetricCode, units);
    }
}
