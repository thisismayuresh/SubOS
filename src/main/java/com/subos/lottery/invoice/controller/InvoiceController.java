package com.subos.lottery.invoice.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.security.ApiPrincipal;
import com.subos.lottery.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.subos.lottery.invoice.service.InvoiceService;

@RestController
@RequestMapping(ApiPaths.V1 + "/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping("/{invoiceId}")
    public InvoiceResponse getInvoice(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID invoiceId
    ) {
        return invoiceService.getInvoice(principal.projectId(), invoiceId);
    }

    @GetMapping("/by-transaction/{transactionId}")
    public InvoiceResponse getInvoiceByTransaction(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID transactionId
    ) {
        return invoiceService.getByTransaction(principal.projectId(), transactionId);
    }

    @GetMapping("/customers/{externalId}")
    public PageResponse<InvoiceResponse> listCustomerInvoices(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return invoiceService.listCustomerInvoices(principal.projectId(), externalId, offset, limit);
    }
}
