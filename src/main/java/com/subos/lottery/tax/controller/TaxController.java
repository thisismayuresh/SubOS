package com.subos.lottery.tax.controller;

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
import com.subos.lottery.tax.dto.TaxDtos.TaxRateResponse;
import com.subos.lottery.tax.dto.TaxDtos.UpsertTaxRateRequest;

import jakarta.validation.Valid;
import com.subos.lottery.tax.service.TaxService;

@RestController
@RequestMapping(ApiPaths.V1 + "/taxes")
public class TaxController {

    private final TaxService taxService;

    public TaxController(TaxService taxService) {
        this.taxService = taxService;
    }

    @PostMapping
    public ResponseEntity<TaxRateResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody UpsertTaxRateRequest request
    ) {
        TaxRateResponse response = taxService.create(principal.projectId(), request);
        return ResponseEntity.created(URI.create(ApiPaths.V1 + "/taxes/" + response.id())).body(response);
    }

    @GetMapping
    public List<TaxRateResponse> list(@AuthenticationPrincipal ApiPrincipal principal) {
        return taxService.list(principal.projectId());
    }

    @PutMapping("/{taxRateId}")
    public TaxRateResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID taxRateId,
            @Valid @RequestBody UpsertTaxRateRequest request
    ) {
        return taxService.update(principal.projectId(), taxRateId, request);
    }

    @DeleteMapping("/{taxRateId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID taxRateId
    ) {
        taxService.delete(principal.projectId(), taxRateId);
        return ResponseEntity.noContent().build();
    }
}
