package com.subos.wallet.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;
import com.subos.wallet.dto.WalletDtos.CreditWalletRequest;
import com.subos.wallet.dto.WalletDtos.DebitWalletRequest;
import com.subos.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.wallet.dto.WalletDtos.WalletLedgerResponse;
import com.subos.wallet.dto.WalletDtos.WalletMutationResponse;

import jakarta.validation.Valid;
import com.subos.wallet.enums.WalletTransactionType;
import com.subos.wallet.service.WalletService;

@AuthenticatedApi
@RestController
@RequestMapping("/users/{externalId}/wallet")
public class WalletController {

    private final WalletService walletService;
    private final UserRepository userRepository;

    public WalletController(WalletService walletService, UserRepository userRepository) {
        this.walletService = walletService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public WalletBalanceResponse getBalance(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId
    ) {
        User user = userRepository.getByProjectIdAndExternalId(principal.projectId(), externalId);
        return walletService.getBalance(principal.projectId(), user.getId());
    }

    @PostMapping("/credit")
    public WalletMutationResponse credit(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreditWalletRequest request
    ) {
        User user = userRepository.getByProjectIdAndExternalId(principal.projectId(), externalId);
        return walletService.credit(
                principal.projectId(),
                user.getId(),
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
        User user = userRepository.getByProjectIdAndExternalId(principal.projectId(), externalId);
        return walletService.debit(
                principal.projectId(),
                user.getId(),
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
        User user = userRepository.getByProjectIdAndExternalId(principal.projectId(), externalId);
        return walletService.getLedger(principal.projectId(), user.getId(), offset, limit);
    }
}
