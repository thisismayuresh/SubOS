package com.subos.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(
        name = "memberships",
        indexes = {
                @Index(name = "idx_memberships_user_active", columnList = "user_id, is_active"),
                @Index(name = "idx_memberships_expiry", columnList = "expiry_date")
        }
)
public class Membership extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "plan_id", nullable = false)
    private UUID planId;

    @Column(name = "subscription_id", length = 255)
    private String subscriptionId;

    @Column(name = "membership_date", nullable = false)
    private LocalDate membershipDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "canceled_on")
    private LocalDate canceledOn;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Column(name = "charge", nullable = false, precision = 19, scale = 2)
    private BigDecimal charge = BigDecimal.ZERO;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "meta", nullable = false, columnDefinition = "jsonb")
    private JsonNode meta = JsonNodeFactory.instance.objectNode();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "usage", nullable = false, columnDefinition = "jsonb")
    private JsonNode usage = JsonNodeFactory.instance.objectNode();

    @Column(name = "invoice_id", length = 80)
    private String invoiceId;

    @Column(name = "currency", length = 3)
    private String currency;

    @Version
    @Column(name = "version", nullable = false)
    private long version;
}
