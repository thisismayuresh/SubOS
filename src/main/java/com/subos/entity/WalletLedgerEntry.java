package com.subos.entity;

import java.math.BigDecimal;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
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
import com.subos.wallet.enums.WalletTransactionType;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(
        name = "wallet_ledger_entries",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_wallet_ledger_project_idempotency",
                columnNames = {"project_id", "idempotency_key"}
        ),
        indexes = {
                @Index(name = "idx_wallet_ledger_user_created", columnList = "project_id, user_id, created_at")
        }
)
public class WalletLedgerEntry extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "wallet_account_id", nullable = false, updatable = false)
    private UUID walletAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 40)
    private WalletTransactionType transactionType;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "available_delta", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableDelta = BigDecimal.ZERO;

    @Column(name = "held_delta", nullable = false, precision = 19, scale = 2)
    private BigDecimal heldDelta = BigDecimal.ZERO;

    @Column(name = "available_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableAfter = BigDecimal.ZERO;

    @Column(name = "held_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal heldAfter = BigDecimal.ZERO;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "reference_type", length = 50)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "description", length = 255)
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, columnDefinition = "jsonb")
    private JsonNode metadata = JsonNodeFactory.instance.objectNode();
}
