package com.subos.entity;

import java.time.Instant;
import java.util.UUID;

import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(
        name = "coupon_redemptions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_coupon_redemptions_coupon_user",
                columnNames = {"project_id", "coupon_id", "user_id"}
        ),
        indexes = {
                @Index(name = "idx_coupon_redemptions_coupon", columnList = "project_id, coupon_id")
        }
)
public class CouponRedemption extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "coupon_id", nullable = false, updatable = false)
    private UUID couponId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(name = "redeemed_at", nullable = false)
    private Instant redeemedAt;
}
