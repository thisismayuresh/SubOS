package com.subos.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import com.subos.referral.enums.ReferralStatus;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(
        name = "referrals",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_referrals_project_referee",
                        columnNames = {"project_id", "referee_user_id"}
                ),
                @UniqueConstraint(
                        name = "uk_referrals_project_code_referee",
                        columnNames = {"project_id", "referral_code", "referee_user_id"}
                )
        },
        indexes = {
                @Index(name = "idx_referrals_project_referrer", columnList = "project_id, referrer_user_id")
        }
)
public class Referral extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "referrer_user_id", nullable = false, updatable = false)
    private UUID referrerUserId;

    @Column(name = "referee_user_id", nullable = false, updatable = false)
    private UUID refereeUserId;

    @Column(name = "referral_code", nullable = false, length = 32)
    private String referralCode;

    @Column(name = "referee_reward_units", nullable = false, precision = 19, scale = 2)
    private BigDecimal refereeRewardUnits = BigDecimal.ZERO;

    @Column(name = "referrer_reward_units", nullable = false, precision = 19, scale = 2)
    private BigDecimal referrerRewardUnits = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReferralStatus status = ReferralStatus.PENDING;

    @Column(name = "rewarded_at")
    private Instant rewardedAt;
}
