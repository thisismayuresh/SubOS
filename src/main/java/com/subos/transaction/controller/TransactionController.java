package com.subos.transaction.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.transaction.service.TransactionService;

@AuthenticatedApi
@RestController
@RequestMapping("/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping("/{externalId}/history")
    public PageResponse<TransactionResponse> getHistory(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return transactionService.getCustomerHistory(principal.projectId(), externalId, offset, limit);
    }

    @GetMapping("/by-id/{transactionId}")
    public TransactionResponse getTransaction(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID transactionId
    ) {
        return transactionService.getTransaction(principal.projectId(), transactionId);
    }
}
