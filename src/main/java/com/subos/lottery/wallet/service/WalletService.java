package com.subos.lottery.wallet.service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.InsufficientBalanceException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletLedgerResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletMutationResponse;
import com.subos.lottery.wallet.entity.WalletAccount;
import com.subos.lottery.wallet.entity.WalletLedgerEntry;
import com.subos.lottery.wallet.enums.WalletTransactionType;
import com.subos.lottery.wallet.repository.WalletAccountRepository;
import com.subos.lottery.wallet.repository.WalletLedgerEntryRepository;

@Service
public class WalletService {

    private final WalletAccountRepository accountRepository;
    private final WalletLedgerEntryRepository ledgerEntryRepository;

    public WalletService(
            WalletAccountRepository accountRepository,
            WalletLedgerEntryRepository ledgerEntryRepository
    ) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional
    public WalletAccount createAccount(UUID projectId, UUID customerId) {
        Optional<WalletAccount> existing = accountRepository.findByProjectIdAndCustomerId(projectId, customerId);
        if (existing.isPresent()) {
            return existing.get();
        }
        WalletAccount account = new WalletAccount();
        account.setProjectId(projectId);
        account.setCustomerId(customerId);
        account.setAvailableUnits(MoneyUtils.zero());
        account.setHeldUnits(MoneyUtils.zero());
        return accountRepository.save(account);
    }

    @Transactional
    public WalletBalanceResponse getBalance(UUID projectId, UUID customerId) {
        WalletAccount account = findOrCreateAccount(projectId, customerId);
        return WalletBalanceResponse.from(account);
    }

    @Transactional(readOnly = true)
    public WalletBalanceResponse getBalanceOrZero(UUID projectId, UUID customerId) {
        return accountRepository.findByProjectIdAndCustomerId(projectId, customerId)
                .map(WalletBalanceResponse::from)
                .orElseGet(() -> new WalletBalanceResponse(
                        null,
                        customerId,
                        MoneyUtils.zero(),
                        MoneyUtils.zero(),
                        MoneyUtils.zero(),
                        null
                ));
    }

    @Transactional(readOnly = true)
    public PageResponse<WalletLedgerResponse> getLedger(
            UUID projectId,
            UUID customerId,
            int offset,
            int limit
    ) {
        Page<WalletLedgerEntry> page = ledgerEntryRepository
                .findByProjectIdAndCustomerIdOrderByCreatedAtDesc(
                        projectId,
                        customerId,
                        com.subos.lottery.common.api.OffsetPageRequest.of(offset, limit)
                );
        return PageResponse.of(
                page.getContent().stream().map(WalletLedgerResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional
    public WalletMutationResponse credit(
            UUID projectId,
            UUID customerId,
            BigDecimal amount,
            WalletTransactionType type,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        BigDecimal scaledAmount = requirePositiveAmount(amount, type);
        return apply(
                projectId,
                customerId,
                type,
                scaledAmount,
                scaledAmount,
                MoneyUtils.zero(),
                idempotencyKey,
                referenceType,
                referenceId,
                description,
                metadata
        );
    }

    @Transactional
    public WalletMutationResponse debit(
            UUID projectId,
            UUID customerId,
            BigDecimal amount,
            WalletTransactionType type,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        BigDecimal scaledAmount = requirePositiveAmount(amount, type);
        return apply(
                projectId,
                customerId,
                type,
                scaledAmount,
                scaledAmount.negate(),
                MoneyUtils.zero(),
                idempotencyKey,
                referenceType,
                referenceId,
                description,
                metadata
        );
    }

    @Transactional
    public WalletMutationResponse hold(
            UUID projectId,
            UUID customerId,
            BigDecimal amount,
            WalletTransactionType type,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        BigDecimal scaledAmount = requirePositiveAmount(amount, type);
        return apply(
                projectId,
                customerId,
                type,
                scaledAmount,
                scaledAmount.negate(),
                scaledAmount,
                idempotencyKey,
                referenceType,
                referenceId,
                description,
                metadata
        );
    }

    @Transactional
    public WalletMutationResponse releaseHold(
            UUID projectId,
            UUID customerId,
            BigDecimal amount,
            WalletTransactionType type,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        BigDecimal scaledAmount = requirePositiveAmount(amount, type);
        return apply(
                projectId,
                customerId,
                type,
                scaledAmount,
                scaledAmount,
                scaledAmount.negate(),
                idempotencyKey,
                referenceType,
                referenceId,
                description,
                metadata
        );
    }

    @Transactional
    public WalletMutationResponse settleHold(
            UUID projectId,
            UUID customerId,
            BigDecimal heldStake,
            BigDecimal payout,
            WalletTransactionType type,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        BigDecimal scaledStake = requirePositiveAmount(heldStake, type);
        BigDecimal scaledPayout = payout == null ? MoneyUtils.zero() : MoneyUtils.scale(payout);
        if (scaledPayout.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Settlement payout must be zero or greater.");
        }
        return apply(
                projectId,
                customerId,
                type,
                scaledPayout,
                scaledPayout,
                scaledStake.negate(),
                idempotencyKey,
                referenceType,
                referenceId,
                description,
                metadata
        );
    }

    private WalletMutationResponse apply(
            UUID projectId,
            UUID customerId,
            WalletTransactionType type,
            BigDecimal amount,
            BigDecimal availableDelta,
            BigDecimal heldDelta,
            String idempotencyKey,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata
    ) {
        if (type == null) {
            throw new ValidationException("Wallet transaction type is required.");
        }
        String key = normalizeIdempotencyKey(idempotencyKey);

        Optional<WalletLedgerEntry> existing = ledgerEntryRepository
                .findByProjectIdAndIdempotencyKey(projectId, key);
        if (existing.isPresent()) {
            WalletLedgerEntry entry = existing.get();
            if (!entry.getCustomerId().equals(customerId) || entry.getTransactionType() != type) {
                throw new ConflictException("Idempotency-Key was already used with different wallet parameters.");
            }
            return toMutationResponse(entry, true);
        }

        WalletAccount account = accountRepository.findByProjectIdAndCustomerIdForUpdate(projectId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Wallet account not found for customer: " + customerId
                ));

        BigDecimal newAvailable = account.getAvailableUnits().add(availableDelta);
        BigDecimal newHeld = account.getHeldUnits().add(heldDelta);
        if (newAvailable.compareTo(BigDecimal.ZERO) < 0) {
            throw new InsufficientBalanceException(availableDelta.negate(), account.getAvailableUnits());
        }
        if (newHeld.compareTo(BigDecimal.ZERO) < 0) {
            throw new ConflictException("Wallet hold balance cannot become negative.");
        }

        account.setAvailableUnits(MoneyUtils.scale(newAvailable));
        account.setHeldUnits(MoneyUtils.scale(newHeld));

        WalletLedgerEntry entry = new WalletLedgerEntry();
        entry.setProjectId(projectId);
        entry.setCustomerId(customerId);
        entry.setWalletAccountId(account.getId());
        entry.setTransactionType(type);
        entry.setAmount(MoneyUtils.scale(amount));
        entry.setAvailableDelta(MoneyUtils.scale(availableDelta));
        entry.setHeldDelta(MoneyUtils.scale(heldDelta));
        entry.setAvailableAfter(account.getAvailableUnits());
        entry.setHeldAfter(account.getHeldUnits());
        entry.setIdempotencyKey(key);
        entry.setReferenceType(referenceType);
        entry.setReferenceId(referenceId);
        entry.setDescription(description);
        entry.setMetadata(metadata == null ? JsonNodeFactory.instance.objectNode() : metadata.deepCopy());
        WalletLedgerEntry savedEntry = ledgerEntryRepository.save(entry);

        return toMutationResponse(savedEntry, false);
    }

    private BigDecimal requirePositiveAmount(BigDecimal amount, WalletTransactionType type) {
        if (amount == null || MoneyUtils.scale(amount).compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Wallet amount must be greater than zero.");
        }
        if (type == null) {
            throw new ValidationException("Wallet transaction type is required.");
        }
        return MoneyUtils.scale(amount);
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (!StringUtils.hasText(idempotencyKey)) {
            throw new ValidationException("Idempotency-Key is required for wallet mutations.");
        }
        String trimmed = idempotencyKey.trim();
        if (trimmed.length() > 160) {
            throw new ValidationException("Idempotency-Key must not exceed 160 characters.");
        }
        return trimmed;
    }

    private WalletAccount findOrCreateAccount(UUID projectId, UUID customerId) {
        return accountRepository.findByProjectIdAndCustomerId(projectId, customerId)
                .orElseGet(() -> createAccount(projectId, customerId));
    }

    private WalletMutationResponse toMutationResponse(WalletLedgerEntry entry, boolean replayed) {
        return new WalletMutationResponse(
                entry.getId(),
                entry.getTransactionType(),
                entry.getAmount(),
                entry.getAvailableAfter(),
                entry.getHeldAfter(),
                replayed,
                entry.getCreatedAt()
        );
    }
}
