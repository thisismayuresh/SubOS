package com.subos.lottery.wallet.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.wallet.dto.WalletDtos.CreditWalletRequest;
import com.subos.lottery.wallet.dto.WalletDtos.DebitWalletRequest;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletLedgerResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletMutationResponse;

import jakarta.validation.Valid;
import com.subos.lottery.wallet.enums.WalletTransactionType;
import com.subos.lottery.wallet.service.WalletService;

@RestController
@RequestMapping(ApiPaths.V1 + "/customers/{externalId}/wallet")
public class WalletController {

    private final WalletService walletService;
    private final CustomerRepository customerRepository;

    public WalletController(WalletService walletService, CustomerRepository customerRepository) {
        this.walletService = walletService;
        this.customerRepository = customerRepository;
    }

    @GetMapping
    public WalletBalanceResponse getBalance(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        Customer customer = requireCustomer(principal.projectId(), externalId);
        return walletService.getBalance(principal.projectId(), customer.getId());
    }

    @PostMapping("/credit")
    public WalletMutationResponse credit(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreditWalletRequest request
    ) {
        Customer customer = requireCustomer(principal.projectId(), externalId);
        return walletService.credit(
                principal.projectId(),
                customer.getId(),
                request.amount(),
                WalletTransactionType.MANUAL_CREDIT,
                idempotencyKey,
                "MANUAL",
                null,
                request.description(),
                null
        );
    }

    @PostMapping("/debit")
    public WalletMutationResponse debit(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DebitWalletRequest request
    ) {
        Customer customer = requireCustomer(principal.projectId(), externalId);
        return walletService.debit(
                principal.projectId(),
                customer.getId(),
                request.amount(),
                WalletTransactionType.MANUAL_DEBIT,
                idempotencyKey,
                "MANUAL",
                null,
                request.description(),
                null
        );
    }

    @GetMapping("/transactions")
    public PageResponse<WalletLedgerResponse> getTransactions(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        Customer customer = requireCustomer(principal.projectId(), externalId);
        return walletService.getLedger(principal.projectId(), customer.getId(), offset, limit);
    }

    private Customer requireCustomer(java.util.UUID projectId, String externalId) {
        return customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
    }
}
