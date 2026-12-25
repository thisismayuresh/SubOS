package com.subos.checkout.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.checkout.dto.CheckoutDtos.PlanPurchaseResponse;
import com.subos.checkout.dto.CheckoutDtos.PricingQuote;
import com.subos.common.exception.ConflictException;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.common.exception.ValidationException;
import com.subos.common.util.MoneyUtils;
import com.subos.coupon.service.CouponService;
import com.subos.entity.User;
import com.subos.user.repository.UserRepository;
import com.subos.entity.Invoice;
import com.subos.invoice.dto.InvoiceDtos.InvoiceResponse;
import com.subos.invoice.service.InvoiceService;
import com.subos.invoice.service.InvoiceService.BigDecimalAmounts;
import com.subos.entity.Membership;
import com.subos.membership.dto.MembershipDtos.MembershipResponse;
import com.subos.membership.repository.MembershipRepository;
import com.subos.membership.service.MembershipService;
import com.subos.entity.Plan;
import com.subos.entity.Transaction;
import com.subos.plans.enums.PlanKind;
import com.subos.transaction.dto.TransactionDtos.TransactionResponse;
import com.subos.transaction.repository.TransactionRepository;
import com.subos.transaction.enums.TransactionStatus;
import com.subos.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.wallet.dto.WalletDtos.WalletMutationResponse;
import com.subos.wallet.service.WalletService;
import com.subos.wallet.enums.WalletTransactionType;

@Service
public class PlanPurchaseService {

    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final TransactionRepository transactionRepository;
    private final PricingService pricingService;
    private final CouponService couponService;
    private final WalletService walletService;
    private final InvoiceService invoiceService;
    private final Clock clock;

    public PlanPurchaseService(
            UserRepository userRepository,
            MembershipRepository membershipRepository,
            MembershipService membershipService,
            TransactionRepository transactionRepository,
            PricingService pricingService,
            CouponService couponService,
            WalletService walletService,
            InvoiceService invoiceService,
            Clock clock
    ) {
        this.userRepository = userRepository;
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
            String externalUserId,
            String planIdOrCode,
            String couponCode,
            String rawIdempotencyKey
    ) {
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);
        User user = userRepository.getByProjectIdAndExternalIdForUpdate(
                projectId,
                externalUserId
        );

        Optional<Transaction> replayTransaction = transactionRepository
                .findByProjectIdAndIdempotencyKey(projectId, idempotencyKey);
        if (replayTransaction.isPresent()) {
            return buildReplayResponse(projectId, user, replayTransaction.get(), planIdOrCode, couponCode);
        }

        Plan plan = pricingService.resolvePlan(projectId, planIdOrCode);
        PricingQuote quote = pricingService.quoteForPurchase(projectId, user.getId(), plan, couponCode);

        Transaction transaction = createTransaction(projectId, user, plan, quote, idempotencyKey);

        WalletMutationResponse walletMutation = null;
        if (quote.totalAmount().signum() > 0) {
            walletMutation = walletService.debit(
                    projectId,
                    user.getId(),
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

        boolean isAddon = plan.getPlanKind() == PlanKind.ADDON;
        Membership membership = isAddon
                ? membershipService.applyAddon(projectId, user.getId(), plan)
                : membershipService.activateMembership(projectId, user.getId(), plan, null);

        LocalDate issuedDate = isAddon ? LocalDate.now(clock) : membership.getMembershipDate();
        LocalDate dueDate = isAddon ? issuedDate : membership.getExpiryDate();
        Invoice invoice = invoiceService.createInvoice(
                projectId,
                user.getId(),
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
                issuedDate,
                dueDate
        );

        if (!isAddon || membership.getInvoiceId() == null) {
            membership.setInvoiceId(invoice.getId().toString());
            membershipRepository.save(membership);
        }

        transaction.setMembershipId(membership.getId());
        transaction.setInvoiceId(invoice.getId());
        transaction.setStatus(TransactionStatus.SUCCESS);
        transaction.setCompletedAt(Instant.now(clock));
        transaction.setMetadata(transactionMetadata(invoice, membership, quote, walletMutation));
        Transaction savedTransaction = transactionRepository.save(transaction);

        if (quote.couponId() != null) {
            couponService.recordRedemption(projectId, quote.couponId(), user.getId(), savedTransaction.getId());
        }

        MembershipResponse membershipResponse = membershipService.describe(projectId, membership.getId());
        InvoiceResponse invoiceResponse = InvoiceResponse.from(invoice);
        WalletBalanceResponse walletResponse = walletService.getBalance(projectId, user.getId());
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
            User user,
            Plan plan,
            PricingQuote quote,
            String idempotencyKey
    ) {
        Transaction transaction = new Transaction();
        transaction.setProjectId(projectId);
        transaction.setUserId(user.getId());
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
            User user,
            Transaction transaction,
            String planIdOrCode,
            String couponCode
    ) {
        if (!transaction.getUserId().equals(user.getId())) {
            throw new ConflictException("Idempotency-Key was already used for a different user.");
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
        WalletBalanceResponse walletResponse = walletService.getBalance(projectId, user.getId());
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
