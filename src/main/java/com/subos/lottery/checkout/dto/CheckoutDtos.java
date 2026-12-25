package com.subos.lottery.checkout.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.subos.lottery.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.subos.lottery.membership.dto.MembershipDtos.MembershipResponse;
import com.subos.lottery.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;

import jakarta.validation.constraints.Size;

public final class CheckoutDtos {

    private CheckoutDtos() {
    }

    public record PricingQuote(
            UUID planId,
            String planCode,
            String planName,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal taxPercentage,
            String taxLabel,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            UUID couponId,
            String couponCode
    ) {
    }

    public record PurchasePlanRequest(
            @Size(max = 80) String couponCode
    ) {
    }

    public record PlanPurchaseResponse(
            TransactionResponse transaction,
            MembershipResponse membership,
            InvoiceResponse invoice,
            WalletBalanceResponse wallet,
            boolean replayed
    ) {
    }
}
