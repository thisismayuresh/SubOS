package com.subos.lottery.betting.entity;

import java.math.BigDecimal;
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
import com.subos.lottery.betting.enums.BetSelectionResult;

@Entity
@Table(
        name = "bet_selections",
        indexes = {
                @Index(name = "idx_bet_selections_market", columnList = "market_id")
        }
)
public class BetSelection extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "market_id", nullable = false, updatable = false)
    private UUID marketId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "odds", nullable = false, precision = 19, scale = 4)
    private BigDecimal odds;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 20)
    private BetSelectionResult result = BetSelectionResult.PENDING;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public UUID getId() {
        return id;
    }

    public UUID getMarketId() {
        return marketId;
    }

    public void setMarketId(UUID marketId) {
        this.marketId = marketId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getOdds() {
        return odds;
    }

    public void setOdds(BigDecimal odds) {
        this.odds = odds;
    }

    public BetSelectionResult getResult() {
        return result;
    }

    public void setResult(BetSelectionResult result) {
        this.result = result;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
