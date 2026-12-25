package com.subos.customer.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.customer.dto.CustomerDtos.CreateCustomerRequest;
import com.subos.customer.dto.CustomerDtos.CustomerResponse;
import com.subos.customer.dto.CustomerDtos.UpdateCustomerRequest;

import jakarta.validation.Valid;
import com.subos.customer.service.CustomerService;

@AuthenticatedApi
@RestController
@RequestMapping("/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> create(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateCustomerRequest request
    ) {
        CustomerResponse response = customerService.create(principal.projectId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/customers/{externalId}")
                .buildAndExpand(response.externalId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public PageResponse<CustomerResponse> list(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return customerService.list(principal.projectId(), search, offset, limit);
    }

    @GetMapping("/{externalId}")
    public CustomerResponse get(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        return customerService.get(principal.projectId(), externalId);
    }

    @PutMapping("/{externalId}")
    public CustomerResponse update(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @Valid @RequestBody UpdateCustomerRequest request
    ) {
        return customerService.update(principal.projectId(), externalId, request);
    }

    @DeleteMapping("/{externalId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        customerService.delete(principal.projectId(), externalId);
        return ResponseEntity.noContent().build();
    }
}
