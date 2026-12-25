package com.subos.lottery.wallet.entity;

import java.math.BigDecimal;
import java.util.UUID;

import com.subos.lottery.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(
        name = "wallet_accounts",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_wallet_accounts_project_customer",
                columnNames = {"project_id", "customer_id"}
        )
)
public class WalletAccount extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "available_units", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableUnits = BigDecimal.ZERO;

    @Column(name = "held_units", nullable = false, precision = 19, scale = 2)
    private BigDecimal heldUnits = BigDecimal.ZERO;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public void setProjectId(UUID projectId) {
        this.projectId = projectId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public void setCustomerId(UUID customerId) {
        this.customerId = customerId;
    }

    public BigDecimal getAvailableUnits() {
        return availableUnits;
    }

    public void setAvailableUnits(BigDecimal availableUnits) {
        this.availableUnits = availableUnits;
    }

    public BigDecimal getHeldUnits() {
        return heldUnits;
    }

    public void setHeldUnits(BigDecimal heldUnits) {
        this.heldUnits = heldUnits;
    }

    public long getVersion() {
        return version;
    }
}
