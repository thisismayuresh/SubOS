package com.subos.lottery.betting.entity;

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
import jakarta.persistence.Version;
import com.subos.lottery.betting.enums.BetStatus;

@Entity
@Table(
        name = "bets",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_bets_project_idempotency",
                        columnNames = {"project_id", "idempotency_key"}
                )
        },
        indexes = {
                @Index(name = "idx_bets_project_customer_created", columnList = "project_id, customer_id, created_at"),
                @Index(name = "idx_bets_project_event_status", columnList = "project_id, event_id, status")
        }
)
public class Bet extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_name", nullable = false, length = 200)
    private String eventName;

    @Column(name = "market_id", nullable = false, updatable = false)
    private UUID marketId;

    @Column(name = "market_name", nullable = false, length = 200)
    private String marketName;

    @Column(name = "selection_id", nullable = false, updatable = false)
    private UUID selectionId;

    @Column(name = "selection_name", nullable = false, length = 200)
    private String selectionName;

    @Column(name = "stake_units", nullable = false, precision = 19, scale = 2)
    private BigDecimal stakeUnits = BigDecimal.ZERO;

    @Column(name = "odds", nullable = false, precision = 19, scale = 4)
    private BigDecimal odds;

    @Column(name = "potential_payout", nullable = false, precision = 19, scale = 2)
    private BigDecimal potentialPayout = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BetStatus status = BetStatus.OPEN;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "hold_ledger_entry_id")
    private UUID holdLedgerEntryId;

    @Column(name = "settlement_ledger_entry_id")
    private UUID settlementLedgerEntryId;

    @Column(name = "placed_at", nullable = false)
    private Instant placedAt;

    @Column(name = "settled_at")
    private Instant settledAt;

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

    public UUID getEventId() {
        return eventId;
    }

    public void setEventId(UUID eventId) {
        this.eventId = eventId;
    }

    public String getEventName() {
        return eventName;
    }

    public void setEventName(String eventName) {
        this.eventName = eventName;
    }

    public UUID getMarketId() {
        return marketId;
    }

    public void setMarketId(UUID marketId) {
        this.marketId = marketId;
    }

    public String getMarketName() {
        return marketName;
    }

    public void setMarketName(String marketName) {
        this.marketName = marketName;
    }

    public UUID getSelectionId() {
        return selectionId;
    }

    public void setSelectionId(UUID selectionId) {
        this.selectionId = selectionId;
    }

    public String getSelectionName() {
        return selectionName;
    }

    public void setSelectionName(String selectionName) {
        this.selectionName = selectionName;
    }

    public BigDecimal getStakeUnits() {
        return stakeUnits;
    }

    public void setStakeUnits(BigDecimal stakeUnits) {
        this.stakeUnits = stakeUnits;
    }

    public BigDecimal getOdds() {
        return odds;
    }

    public void setOdds(BigDecimal odds) {
        this.odds = odds;
    }

    public BigDecimal getPotentialPayout() {
        return potentialPayout;
    }

    public void setPotentialPayout(BigDecimal potentialPayout) {
        this.potentialPayout = potentialPayout;
    }

    public BetStatus getStatus() {
        return status;
    }

    public void setStatus(BetStatus status) {
        this.status = status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public UUID getHoldLedgerEntryId() {
        return holdLedgerEntryId;
    }

    public void setHoldLedgerEntryId(UUID holdLedgerEntryId) {
        this.holdLedgerEntryId = holdLedgerEntryId;
    }

    public UUID getSettlementLedgerEntryId() {
        return settlementLedgerEntryId;
    }

    public void setSettlementLedgerEntryId(UUID settlementLedgerEntryId) {
        this.settlementLedgerEntryId = settlementLedgerEntryId;
    }

    public Instant getPlacedAt() {
        return placedAt;
    }

    public void setPlacedAt(Instant placedAt) {
        this.placedAt = placedAt;
    }

    public Instant getSettledAt() {
        return settledAt;
    }

    public void setSettledAt(Instant settledAt) {
        this.settledAt = settledAt;
    }

    public long getVersion() {
        return version;
    }
}
