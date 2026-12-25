package com.subos.lottery.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.transaction.entity.Transaction;
import com.subos.lottery.transaction.enums.TransactionStatus;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    public record TransactionResponse(
            UUID id,
            String transactionCode,
            UUID customerId,
            UUID membershipId,
            UUID planId,
            String planCode,
            String planName,
            UUID invoiceId,
            UUID couponId,
            String couponCode,
            TransactionStatus status,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal walletDebitedUnits,
            String currency,
            String description,
            JsonNode metadata,
            Instant completedAt,
            Instant createdAt
    ) {

        public static TransactionResponse from(Transaction transaction) {
            return new TransactionResponse(
                    transaction.getId(),
                    transaction.getTransactionCode(),
                    transaction.getCustomerId(),
                    transaction.getMembershipId(),
                    transaction.getPlanId(),
                    transaction.getPlanCode(),
                    transaction.getPlanName(),
                    transaction.getInvoiceId(),
                    transaction.getCouponId(),
                    transaction.getCouponCode(),
                    transaction.getStatus(),
                    transaction.getSubtotalAmount(),
                    transaction.getDiscountAmount(),
                    transaction.getTaxAmount(),
                    transaction.getAmount(),
                    transaction.getWalletDebitedUnits(),
                    transaction.getCurrency(),
                    transaction.getDescription(),
                    transaction.getMetadata(),
                    transaction.getCompletedAt(),
                    transaction.getCreatedAt()
            );
        }
    }
}
