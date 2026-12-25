package com.subos.lottery.invoice.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.common.api.OffsetPageRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.coupon.entity.Coupon;
import com.subos.lottery.invoice.entity.Invoice;
import com.subos.lottery.invoice.enums.InvoiceStatus;
import com.subos.lottery.invoice.repository.InvoiceRepository;

@Service
public class InvoiceService {

    private static final DateTimeFormatter NUMBER_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public Invoice createInvoice(
            UUID projectId,
            UUID customerId,
            UUID membershipId,
            UUID transactionId,
            Plan plan,
            BigDecimalAmounts amounts,
            LocalDate issuedDate,
            LocalDate dueDate
    ) {
        Invoice invoice = new Invoice();
        invoice.setProjectId(projectId);
        invoice.setCustomerId(customerId);
        invoice.setMembershipId(membershipId);
        invoice.setTransactionId(transactionId);
        invoice.setInvoiceNumber(generateInvoiceNumber(issuedDate));
        invoice.setStatus(InvoiceStatus.PAID);
        invoice.setIssuedDate(issuedDate);
        invoice.setDueDate(dueDate);
        invoice.setCurrency(plan.getCurrency());
        invoice.setSubtotalAmount(amounts.subtotalAmount());
        invoice.setDiscountAmount(amounts.discountAmount());
        invoice.setTaxAmount(amounts.taxAmount());
        invoice.setTotalAmount(amounts.totalAmount());
        invoice.setLineItems(buildLineItems(plan, amounts));
        invoice.setPaidAt(Instant.now(clock));
        return invoiceRepository.save(invoice);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID projectId, UUID invoiceId) {
        return InvoiceResponse.from(invoiceRepository.findByIdAndProjectId(invoiceId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId)));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getByTransaction(UUID projectId, UUID transactionId) {
        Invoice invoice = invoiceRepository.findByTransactionIdAndProjectId(transactionId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found for transaction: " + transactionId
                ));
        return InvoiceResponse.from(invoice);
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> listCustomerInvoices(
            UUID projectId,
            String externalId,
            int offset,
            int limit
    ) {
        Customer customer = customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
        var page = invoiceRepository.findAllByProjectIdAndCustomerIdOrderByIssuedDateDescCreatedAtDesc(
                projectId,
                customer.getId(),
                OffsetPageRequest.of(offset, limit)
        );
        return PageResponse.of(
                page.getContent().stream().map(InvoiceResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional(readOnly = true)
    public Invoice requireInvoice(UUID projectId, UUID transactionId) {
        return invoiceRepository.findByTransactionIdAndProjectId(transactionId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found for transaction: " + transactionId
                ));
    }

    private ArrayNode buildLineItems(Plan plan, BigDecimalAmounts amounts) {
        ArrayNode lineItems = objectMapper.createArrayNode();

        ObjectNode planLine = lineItems.addObject();
        planLine.put("description", "Plan " + plan.getName() + " (" + plan.getInterval() + ")");
        planLine.put("quantity", 1);
        planLine.set("unitAmount", objectMapper.getNodeFactory().numberNode(amounts.subtotalAmount()));
        planLine.set("amount", objectMapper.getNodeFactory().numberNode(amounts.subtotalAmount()));

        if (amounts.discountAmount().signum() > 0) {
            ObjectNode discountLine = lineItems.addObject();
            discountLine.put("description", "Coupon discount"
                    + (amounts.couponCode() == null ? "" : " (" + amounts.couponCode() + ")"));
            discountLine.put("quantity", 1);
            discountLine.set(
                    "unitAmount",
                    objectMapper.getNodeFactory().numberNode(amounts.discountAmount().negate())
            );
            discountLine.set(
                    "amount",
                    objectMapper.getNodeFactory().numberNode(amounts.discountAmount().negate())
            );
        }

        if (amounts.taxAmount().signum() > 0) {
            ObjectNode taxLine = lineItems.addObject();
            taxLine.put("description", amounts.taxLabel() == null ? "Tax" : amounts.taxLabel());
            taxLine.put("quantity", 1);
            taxLine.set("unitAmount", objectMapper.getNodeFactory().numberNode(amounts.taxAmount()));
            taxLine.set("amount", objectMapper.getNodeFactory().numberNode(amounts.taxAmount()));
        }
        return lineItems;
    }

    private String generateInvoiceNumber(LocalDate issuedDate) {
        String datePart = issuedDate.format(NUMBER_DATE);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        return "INV-" + datePart + "-" + randomPart;
    }

    public record BigDecimalAmounts(
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String taxLabel,
            String couponCode
    ) {
    }
}
