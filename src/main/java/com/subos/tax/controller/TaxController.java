package com.subos.tax.controller;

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
import com.subos.tax.dto.TaxDtos.TaxRateResponse;
import com.subos.tax.dto.TaxDtos.UpsertTaxRateRequest;

import jakarta.validation.Valid;
import com.subos.tax.service.TaxService;

@AuthenticatedApi
@RestController
@RequestMapping("/taxes")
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
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/taxes/{taxRateId}")
                .buildAndExpand(response.id())
                .toUri()).body(response);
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
