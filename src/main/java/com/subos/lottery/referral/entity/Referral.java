package com.subos.lottery.referral.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.subos.lottery.common.persistence.AuditableEntity;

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
import com.subos.lottery.referral.enums.ReferralStatus;

@Entity
@Table(
        name = "referrals",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_referrals_project_referee",
                        columnNames = {"project_id", "referee_customer_id"}
                ),
                @UniqueConstraint(
                        name = "uk_referrals_project_code_referee",
                        columnNames = {"project_id", "referral_code", "referee_customer_id"}
                )
        },
        indexes = {
                @Index(name = "idx_referrals_project_referrer", columnList = "project_id, referrer_customer_id")
        }
)
public class Referral extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "referrer_customer_id", nullable = false, updatable = false)
    private UUID referrerCustomerId;

    @Column(name = "referee_customer_id", nullable = false, updatable = false)
    private UUID refereeCustomerId;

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

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public void setProjectId(UUID projectId) {
        this.projectId = projectId;
    }

    public UUID getReferrerCustomerId() {
        return referrerCustomerId;
    }

    public void setReferrerCustomerId(UUID referrerCustomerId) {
        this.referrerCustomerId = referrerCustomerId;
    }

    public UUID getRefereeCustomerId() {
        return refereeCustomerId;
    }

    public void setRefereeCustomerId(UUID refereeCustomerId) {
        this.refereeCustomerId = refereeCustomerId;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    public BigDecimal getRefereeRewardUnits() {
        return refereeRewardUnits;
    }

    public void setRefereeRewardUnits(BigDecimal refereeRewardUnits) {
        this.refereeRewardUnits = refereeRewardUnits;
    }

    public BigDecimal getReferrerRewardUnits() {
        return referrerRewardUnits;
    }

    public void setReferrerRewardUnits(BigDecimal referrerRewardUnits) {
        this.referrerRewardUnits = referrerRewardUnits;
    }

    public ReferralStatus getStatus() {
        return status;
    }

    public void setStatus(ReferralStatus status) {
        this.status = status;
    }

    public Instant getRewardedAt() {
        return rewardedAt;
    }

    public void setRewardedAt(Instant rewardedAt) {
        this.rewardedAt = rewardedAt;
    }
}
