package com.subos.plans.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.plans.dto.PlanDtos.CreatePlanRequest;
import com.subos.plans.dto.PlanDtos.PlanResponse;
import com.subos.plans.dto.PlanDtos.UpdatePlanRequest;

import jakarta.validation.Valid;
import com.subos.plans.service.PlanService;

@AuthenticatedApi
@RestController
@RequestMapping("/plans")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @PostMapping
    public ResponseEntity<PlanResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreatePlanRequest request
    ) {
        PlanResponse response = planService.create(principal.projectId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/plans/{planIdOrCode}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<PlanResponse> list(@AuthenticationPrincipal ApiPrincipal principal) {
        return planService.list(principal.projectId());
    }

    @GetMapping("/{planIdOrCode}")
    public PlanResponse get(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String planIdOrCode
    ) {
        return planService.get(principal.projectId(), planIdOrCode);
    }

    @PutMapping("/{planId}")
    public PlanResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID planId,
            @Valid @RequestBody UpdatePlanRequest request
    ) {
        return planService.update(principal.projectId(), planId, request);
    }

    @DeleteMapping("/{planId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID planId
    ) {
        planService.delete(principal.projectId(), planId);
        return ResponseEntity.noContent().build();
    }
}
