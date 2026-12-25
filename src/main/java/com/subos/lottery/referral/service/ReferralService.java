package com.subos.lottery.referral.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.InvalidReferralException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.config.AppProperties;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.customer.service.ReferralCodeGenerator;
import com.subos.lottery.referral.dto.ReferralDtos.ApplyReferralRequest;
import com.subos.lottery.referral.dto.ReferralDtos.ReferralResponse;
import com.subos.lottery.wallet.service.WalletService;
import com.subos.lottery.wallet.enums.WalletTransactionType;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;
import com.subos.lottery.referral.entity.Referral;
import com.subos.lottery.referral.enums.ReferralStatus;
import com.subos.lottery.referral.repository.ReferralRepository;

@Service
public class ReferralService {

    private final ReferralRepository referralRepository;
    private final CustomerRepository customerRepository;
    private final ReferralCodeGenerator codeGenerator;
    private final WalletService walletService;
    private final WebhookService webhookService;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ReferralService(
            ReferralRepository referralRepository,
            CustomerRepository customerRepository,
            ReferralCodeGenerator codeGenerator,
            WalletService walletService,
            WebhookService webhookService,
            AppProperties appProperties,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.referralRepository = referralRepository;
        this.customerRepository = customerRepository;
        this.codeGenerator = codeGenerator;
        this.walletService = walletService;
        this.webhookService = webhookService;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ReferralResponse applyReferral(UUID projectId, UUID refereeCustomerId, String rawReferralCode) {
        String referralCode = codeGenerator.normalize(rawReferralCode);
        Customer referee = customerRepository.findByIdAndProjectIdForUpdate(refereeCustomerId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + refereeCustomerId));

        if (referee.getReferredByCustomerId() != null
                || referralRepository.existsByProjectIdAndRefereeCustomerId(projectId, referee.getId())) {
            throw new InvalidReferralException("This customer has already been referred.");
        }

        Customer referrer = customerRepository.findByProjectIdAndReferralCode(projectId, referralCode)
                .orElseThrow(() -> new InvalidReferralException("Referral code is invalid."));

        if (referrer.getId().equals(referee.getId())) {
            throw new InvalidReferralException("A customer cannot refer themselves.");
        }
        if (referee.getEmail().equalsIgnoreCase(referrer.getEmail())) {
            throw new InvalidReferralException("A customer cannot be referred by the same email identity.");
        }

        long existingReferrals = referralRepository.countByProjectIdAndReferrerCustomerId(projectId, referrer.getId());
        int maxReferrals = appProperties.referral().maxReferralsPerCustomer();
        if (maxReferrals <= 0 || existingReferrals >= maxReferrals) {
            throw new InvalidReferralException("This referral code has reached its maximum number of referrals.");
        }

        BigDecimal refereeReward = requireReward(appProperties.referral().refereeRewardUnits(), "referee reward");
        BigDecimal referrerReward = requireReward(appProperties.referral().referrerRewardUnits(), "referrer reward");

        referee.setReferredByCustomerId(referrer.getId());
        customerRepository.save(referee);

        Referral referral = new Referral();
        referral.setProjectId(projectId);
        referral.setReferrerCustomerId(referrer.getId());
        referral.setRefereeCustomerId(referee.getId());
        referral.setReferralCode(referralCode);
        referral.setRefereeRewardUnits(refereeReward);
        referral.setReferrerRewardUnits(referrerReward);
        referral.setStatus(ReferralStatus.PENDING);
        Referral savedReferral = referralRepository.save(referral);

        if (refereeReward.compareTo(BigDecimal.ZERO) > 0) {
            walletService.credit(
                    projectId,
                    referee.getId(),
                    refereeReward,
                    WalletTransactionType.REFERRAL_REWARD,
                    "referral:" + savedReferral.getId() + ":referee",
                    "REFERRAL",
                    savedReferral.getId(),
                    "Referral signup reward",
                    referralMetadata(savedReferral, true)
            );
        }
        if (referrerReward.compareTo(BigDecimal.ZERO) > 0) {
            walletService.credit(
                    projectId,
                    referrer.getId(),
                    referrerReward,
                    WalletTransactionType.REFERRAL_REWARD,
                    "referral:" + savedReferral.getId() + ":referrer",
                    "REFERRAL",
                    savedReferral.getId(),
                    "Referral reward for inviting a customer",
                    referralMetadata(savedReferral, false)
            );
        }

        savedReferral.setStatus(ReferralStatus.REWARDED);
        savedReferral.setRewardedAt(Instant.now(clock));
        Referral rewardedReferral = referralRepository.save(savedReferral);

        ObjectNode webhookPayload = objectMapper.createObjectNode();
        webhookPayload.put("referralId", rewardedReferral.getId().toString());
        webhookPayload.put("referrerCustomerId", rewardedReferral.getReferrerCustomerId().toString());
        webhookPayload.put("refereeCustomerId", rewardedReferral.getRefereeCustomerId().toString());
        webhookPayload.put("referralCode", rewardedReferral.getReferralCode());
        webhookPayload.put("refereeRewardUnits", rewardedReferral.getRefereeRewardUnits());
        webhookPayload.put("referrerRewardUnits", rewardedReferral.getReferrerRewardUnits());
        webhookPayload.put("rewardedAt", rewardedReferral.getRewardedAt().toString());
        webhookService.enqueue(projectId, WebhookEventType.REFERRAL_REWARDED, webhookPayload);

        return ReferralResponse.from(rewardedReferral);
    }

    @Transactional
    public ReferralResponse applyReferralByExternalId(UUID projectId, ApplyReferralRequest request) {
        Customer referee = customerRepository
                .findByProjectIdAndExternalId(projectId, request.externalId().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found: " + request.externalId()
                ));
        return applyReferral(projectId, referee.getId(), request.referralCode());
    }

    @Transactional(readOnly = true)
    public PageResponse<ReferralResponse> listReferrals(
            UUID projectId,
            String externalId,
            int offset,
            int limit
    ) {
        Customer referrer = customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
        var page = referralRepository.findAllByProjectIdAndReferrerCustomerIdOrderByCreatedAtDesc(
                projectId,
                referrer.getId(),
                com.subos.lottery.common.api.OffsetPageRequest.of(offset, limit)
        );
        return PageResponse.of(
                page.getContent().stream().map(ReferralResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    private BigDecimal requireReward(BigDecimal configuredReward, String label) {
        if (configuredReward == null || configuredReward.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("Invalid referral configuration: " + label + " must be zero or greater.");
        }
        return MoneyUtils.scale(configuredReward);
    }

    private JsonNode referralMetadata(Referral referral, boolean refereeSide) {
        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        metadata.put("referralId", referral.getId().toString());
        metadata.put("referralCode", referral.getReferralCode());
        metadata.put("side", refereeSide ? "referee" : "referrer");
        metadata.put("counterpartyCustomerId",
                (refereeSide ? referral.getReferrerCustomerId() : referral.getRefereeCustomerId()).toString());
        return metadata;
    }
}
