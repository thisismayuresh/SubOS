package com.subos.lottery.checkout.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.checkout.dto.CheckoutDtos.PlanPurchaseResponse;
import com.subos.lottery.checkout.dto.CheckoutDtos.PricingQuote;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.coupon.service.CouponService;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.invoice.entity.Invoice;
import com.subos.lottery.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.subos.lottery.invoice.service.InvoiceService;
import com.subos.lottery.invoice.service.InvoiceService.BigDecimalAmounts;
import com.subos.lottery.membership.entity.Membership;
import com.subos.lottery.membership.dto.MembershipDtos.MembershipResponse;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.plans.entity.Plan;
import com.subos.lottery.transaction.entity.Transaction;
import com.subos.lottery.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.lottery.transaction.repository.TransactionRepository;
import com.subos.lottery.transaction.enums.TransactionStatus;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletMutationResponse;
import com.subos.lottery.wallet.service.WalletService;
import com.subos.lottery.wallet.enums.WalletTransactionType;

@Service
public class PlanPurchaseService {

    private final CustomerRepository customerRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final TransactionRepository transactionRepository;
    private final PricingService pricingService;
    private final CouponService couponService;
    private final WalletService walletService;
    private final InvoiceService invoiceService;
    private final Clock clock;

    public PlanPurchaseService(
            CustomerRepository customerRepository,
            MembershipRepository membershipRepository,
            MembershipService membershipService,
            TransactionRepository transactionRepository,
            PricingService pricingService,
            CouponService couponService,
            WalletService walletService,
            InvoiceService invoiceService,
            Clock clock
    ) {
        this.customerRepository = customerRepository;
        this.membershipRepository = membershipRepository;
        this.membershipService = membershipService;
        this.transactionRepository = transactionRepository;
        this.pricingService = pricingService;
        this.couponService = couponService;
        this.walletService = walletService;
        this.invoiceService = invoiceService;
        this.clock = clock;
    }

    @Transactional
    public PlanPurchaseResponse purchase(
            UUID projectId,
            String externalCustomerId,
            String planIdOrCode,
            String couponCode,
            String rawIdempotencyKey
    ) {
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);
        Customer customer = customerRepository.findByProjectIdAndExternalIdForUpdate(
                        projectId,
                        externalCustomerId
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found: " + externalCustomerId
                ));

        Optional<Transaction> replayTransaction = transactionRepository
                .findByProjectIdAndIdempotencyKey(projectId, idempotencyKey);
        if (replayTransaction.isPresent()) {
            return buildReplayResponse(projectId, customer, replayTransaction.get(), planIdOrCode, couponCode);
        }

        Plan plan = pricingService.resolvePlan(projectId, planIdOrCode);
        PricingQuote quote = pricingService.quoteForPurchase(projectId, customer.getId(), plan, couponCode);

        Transaction transaction = createTransaction(projectId, customer, plan, quote, idempotencyKey);

        WalletMutationResponse walletMutation = null;
        if (quote.totalAmount().signum() > 0) {
            walletMutation = walletService.debit(
                    projectId,
                    customer.getId(),
                    quote.totalAmount(),
                    WalletTransactionType.PLAN_PURCHASE,
                    "purchase:" + idempotencyKey,
                    "TRANSACTION",
                    transaction.getId(),
                    "Plan purchase: " + plan.getCode(),
                    purchaseMetadata(quote, transaction)
            );
            transaction.setWalletDebitedUnits(quote.totalAmount());
            transaction.setWalletLedgerEntryId(walletMutation.ledgerEntryId());
        }

        Membership membership = membershipService.activateMembership(
                projectId,
                customer.getId(),
                plan,
                null
        );

        Invoice invoice = invoiceService.createInvoice(
                projectId,
                customer.getId(),
                membership.getId(),
                transaction.getId(),
                plan,
                new BigDecimalAmounts(
                        quote.subtotalAmount(),
                        quote.discountAmount(),
                        quote.taxAmount(),
                        quote.totalAmount(),
                        quote.taxLabel(),
                        quote.couponCode()
                ),
                membership.getMembershipDate(),
                membership.getExpiryDate()
        );

        membership.setInvoiceId(invoice.getId().toString());
        membershipRepository.save(membership);

        transaction.setMembershipId(membership.getId());
        transaction.setInvoiceId(invoice.getId());
        transaction.setStatus(TransactionStatus.SUCCESS);
        transaction.setCompletedAt(Instant.now(clock));
        transaction.setMetadata(transactionMetadata(invoice, membership, quote, walletMutation));
        Transaction savedTransaction = transactionRepository.save(transaction);

        if (quote.couponId() != null) {
            couponService.recordRedemption(projectId, quote.couponId(), customer.getId(), savedTransaction.getId());
        }

        MembershipResponse membershipResponse = membershipService.describe(projectId, membership.getId());
        InvoiceResponse invoiceResponse = InvoiceResponse.from(invoice);
        WalletBalanceResponse walletResponse = walletService.getBalance(projectId, customer.getId());
        return new PlanPurchaseResponse(
                TransactionResponse.from(savedTransaction),
                membershipResponse,
                invoiceResponse,
                walletResponse,
                false
        );
    }

    private Transaction createTransaction(
            UUID projectId,
            Customer customer,
            Plan plan,
            PricingQuote quote,
            String idempotencyKey
    ) {
        Transaction transaction = new Transaction();
        transaction.setProjectId(projectId);
        transaction.setCustomerId(customer.getId());
        transaction.setPlanId(plan.getId());
        transaction.setPlanCode(plan.getCode());
        transaction.setPlanName(plan.getName());
        transaction.setCouponId(quote.couponId());
        transaction.setCouponCode(quote.couponCode());
        transaction.setTransactionCode(generateTransactionCode());
        transaction.setStatus(TransactionStatus.PENDING);
        transaction.setAmount(quote.totalAmount());
        transaction.setSubtotalAmount(quote.subtotalAmount());
        transaction.setDiscountAmount(quote.discountAmount());
        transaction.setTaxAmount(quote.taxAmount());
        transaction.setWalletDebitedUnits(MoneyUtils.zero());
        transaction.setCurrency(quote.currency());
        transaction.setIdempotencyKey(idempotencyKey);
        transaction.setDescription("Purchase plan " + plan.getName());
        transaction.setMetadata(JsonNodeFactory.instance.objectNode());
        return transactionRepository.save(transaction);
    }

    private PlanPurchaseResponse buildReplayResponse(
            UUID projectId,
            Customer customer,
            Transaction transaction,
            String planIdOrCode,
            String couponCode
    ) {
        if (!transaction.getCustomerId().equals(customer.getId())) {
            throw new ConflictException("Idempotency-Key was already used for a different customer.");
        }
        boolean samePlan = planIdOrCode != null
                && (planIdOrCode.equals(transaction.getPlanCode())
                || planIdOrCode.equals(transaction.getPlanId().toString()));
        if (!samePlan) {
            throw new ConflictException("Idempotency-Key was already used for a different plan.");
        }
        String requestedCoupon = StringUtils.hasText(couponCode) ? couponCode.trim().toUpperCase() : null;
        String existingCoupon = StringUtils.hasText(transaction.getCouponCode())
                ? transaction.getCouponCode()
                : null;
        if (!java.util.Objects.equals(requestedCoupon, existingCoupon)) {
            throw new ConflictException("Idempotency-Key was already used with a different coupon.");
        }
        if (transaction.getMembershipId() == null) {
            throw new ConflictException("The transaction for this Idempotency-Key did not complete.");
        }

        MembershipResponse membershipResponse = membershipService.describe(projectId, transaction.getMembershipId());
        Invoice invoice = invoiceService.requireInvoice(projectId, transaction.getId());
        WalletBalanceResponse walletResponse = walletService.getBalance(projectId, customer.getId());
        return new PlanPurchaseResponse(
                TransactionResponse.from(transaction),
                membershipResponse,
                InvoiceResponse.from(invoice),
                walletResponse,
                true
        );
    }

    private JsonNode purchaseMetadata(PricingQuote quote, Transaction transaction) {
        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        metadata.put("planId", transaction.getPlanId().toString());
        metadata.put("planCode", transaction.getPlanCode());
        metadata.put("couponCode", quote.couponCode());
        metadata.put("currency", quote.currency());
        return metadata;
    }

    private JsonNode transactionMetadata(
            Invoice invoice,
            Membership membership,
            PricingQuote quote,
            WalletMutationResponse walletMutation
    ) {
        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        metadata.put("invoiceNumber", invoice.getInvoiceNumber());
        metadata.put("couponCode", quote.couponCode());
        metadata.put("membershipDate", membership.getMembershipDate().toString());
        metadata.put("expiryDate", membership.getExpiryDate().toString());
        metadata.put("paymentMethod", "WALLET");
        if (walletMutation != null) {
            metadata.put("walletLedgerEntryId", walletMutation.ledgerEntryId().toString());
        }
        return metadata;
    }

    private String normalizeIdempotencyKey(String rawKey) {
        if (!StringUtils.hasText(rawKey)) {
            return UUID.randomUUID().toString();
        }
        String key = rawKey.trim();
        if (key.length() > 160) {
            throw new ValidationException("Idempotency-Key must not exceed 160 characters.");
        }
        return key;
    }

    private String generateTransactionCode() {
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        return "TXN-" + randomPart;
    }
}
