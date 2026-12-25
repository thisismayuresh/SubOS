package com.subos.lottery.invoice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.subos.lottery.invoice.entity.Invoice;
import com.subos.lottery.invoice.enums.InvoiceStatus;

public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record InvoiceResponse(
            UUID id,
            UUID customerId,
            UUID membershipId,
            UUID transactionId,
            String invoiceNumber,
            InvoiceStatus status,
            LocalDate issuedDate,
            LocalDate dueDate,
            String currency,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            JsonNode lineItems,
            Instant paidAt,
            Instant createdAt
    ) {

        public static InvoiceResponse from(Invoice invoice) {
            return new InvoiceResponse(
                    invoice.getId(),
                    invoice.getCustomerId(),
                    invoice.getMembershipId(),
                    invoice.getTransactionId(),
                    invoice.getInvoiceNumber(),
                    invoice.getStatus(),
                    invoice.getIssuedDate(),
                    invoice.getDueDate(),
                    invoice.getCurrency(),
                    invoice.getSubtotalAmount(),
                    invoice.getDiscountAmount(),
                    invoice.getTaxAmount(),
                    invoice.getTotalAmount(),
                    invoice.getLineItems(),
                    invoice.getPaidAt(),
                    invoice.getCreatedAt()
            );
        }
    }
}
