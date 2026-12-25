package com.subos.lottery.referral.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.lottery.referral.entity.Referral;
import com.subos.lottery.referral.enums.ReferralStatus;

public final class ReferralDtos {

    private ReferralDtos() {
    }

    public record ApplyReferralRequest(
            @NotBlank @Size(max = 120) String externalId,
            @NotBlank @Size(max = 32) String referralCode
    ) {
    }

    public record ReferralResponse(
            UUID id,
            UUID referrerCustomerId,
            UUID refereeCustomerId,
            String referralCode,
            BigDecimal refereeRewardUnits,
            BigDecimal referrerRewardUnits,
            ReferralStatus status,
            Instant rewardedAt,
            Instant createdAt
    ) {

        public static ReferralResponse from(Referral referral) {
            return new ReferralResponse(
                    referral.getId(),
                    referral.getReferrerCustomerId(),
                    referral.getRefereeCustomerId(),
                    referral.getReferralCode(),
                    referral.getRefereeRewardUnits(),
                    referral.getReferrerRewardUnits(),
                    referral.getStatus(),
                    referral.getRewardedAt(),
                    referral.getCreatedAt()
            );
        }
    }
}
