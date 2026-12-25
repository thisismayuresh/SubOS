package com.subos.billablemetric.controller;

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

import com.subos.billablemetric.dto.BillableMetricDtos.BillableMetricResponse;
import com.subos.billablemetric.dto.BillableMetricDtos.CreateBillableMetricRequest;
import com.subos.billablemetric.dto.BillableMetricDtos.UpdateBillableMetricRequest;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;

import jakarta.validation.Valid;
import com.subos.billablemetric.service.BillableMetricService;

@AuthenticatedApi
@RestController
@RequestMapping("/billable-metrics")
public class BillableMetricController {

    private final BillableMetricService billableMetricService;

    public BillableMetricController(BillableMetricService billableMetricService) {
        this.billableMetricService = billableMetricService;
    }

    @PostMapping
    public ResponseEntity<BillableMetricResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateBillableMetricRequest request
    ) {
        BillableMetricResponse response = billableMetricService.create(principal.projectId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/billable-metrics/{metricId}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<BillableMetricResponse> list(@AuthenticationPrincipal ApiPrincipal principal) {
        return billableMetricService.list(principal.projectId());
    }

    @GetMapping("/{metricId}")
    public BillableMetricResponse get(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID metricId
    ) {
        return billableMetricService.get(principal.projectId(), metricId);
    }

    @PutMapping("/{metricId}")
    public BillableMetricResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID metricId,
            @Valid @RequestBody UpdateBillableMetricRequest request
    ) {
        return billableMetricService.update(principal.projectId(), metricId, request);
    }

    @DeleteMapping("/{metricId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID metricId
    ) {
        billableMetricService.delete(principal.projectId(), metricId);
        return ResponseEntity.noContent().build();
    }
}
