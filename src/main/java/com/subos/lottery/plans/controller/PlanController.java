package com.subos.lottery.plans.controller;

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

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.plans.dto.PlanDtos.CreatePlanRequest;
import com.subos.lottery.plans.dto.PlanDtos.PlanResponse;
import com.subos.lottery.plans.dto.PlanDtos.UpdatePlanRequest;

import jakarta.validation.Valid;
import com.subos.lottery.plans.service.PlanService;

@RestController
@RequestMapping(ApiPaths.V1 + "/plans")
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
        URI location = URI.create(ApiPaths.V1 + "/plans/" + response.id());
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
