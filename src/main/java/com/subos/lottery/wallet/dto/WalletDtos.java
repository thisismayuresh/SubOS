package com.subos.lottery.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.subos.lottery.wallet.entity.WalletAccount;
import com.subos.lottery.wallet.entity.WalletLedgerEntry;
import com.subos.lottery.wallet.enums.WalletTransactionType;

public final class WalletDtos {

    private WalletDtos() {
    }

    public record CreditWalletRequest(
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @Size(max = 255) String description
    ) {
    }

    public record DebitWalletRequest(
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @Size(max = 255) String description
    ) {
    }

    public record WalletBalanceResponse(
            UUID accountId,
            UUID customerId,
            BigDecimal availableUnits,
            BigDecimal heldUnits,
            BigDecimal totalUnits,
            Instant updatedAt
    ) {

        public static WalletBalanceResponse from(WalletAccount account) {
            BigDecimal available = account.getAvailableUnits();
            BigDecimal held = account.getHeldUnits();
            return new WalletBalanceResponse(
                    account.getId(),
                    account.getCustomerId(),
                    available,
                    held,
                    available.add(held),
                    account.getUpdatedAt()
            );
        }
    }

    public record WalletMutationResponse(
            UUID ledgerEntryId,
            WalletTransactionType type,
            BigDecimal amount,
            BigDecimal availableUnits,
            BigDecimal heldUnits,
            boolean replayed,
            Instant createdAt
    ) {
    }

    public record WalletLedgerResponse(
            UUID id,
            WalletTransactionType type,
            BigDecimal amount,
            BigDecimal availableDelta,
            BigDecimal heldDelta,
            BigDecimal availableAfter,
            BigDecimal heldAfter,
            String referenceType,
            UUID referenceId,
            String description,
            JsonNode metadata,
            Instant createdAt
    ) {

        public static WalletLedgerResponse from(WalletLedgerEntry entry) {
            return new WalletLedgerResponse(
                    entry.getId(),
                    entry.getTransactionType(),
                    entry.getAmount(),
                    entry.getAvailableDelta(),
                    entry.getHeldDelta(),
                    entry.getAvailableAfter(),
                    entry.getHeldAfter(),
                    entry.getReferenceType(),
                    entry.getReferenceId(),
                    entry.getDescription(),
                    entry.getMetadata(),
                    entry.getCreatedAt()
            );
        }
    }
}
