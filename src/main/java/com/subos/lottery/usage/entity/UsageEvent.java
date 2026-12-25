package com.subos.lottery.usage.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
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
import com.subos.lottery.usage.enums.UsageOperation;

@Entity
@Table(
        name = "usage_events",
        indexes = {
                @Index(name = "idx_usage_events_project_customer", columnList = "project_id, customer_id, event_timestamp"),
                @Index(name = "idx_usage_events_project_metric", columnList = "project_id, billable_metric_id")
        }
)
public class UsageEvent extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "billable_metric_id", nullable = false, updatable = false)
    private UUID billableMetricId;

    @Column(name = "membership_id", nullable = false, updatable = false)
    private UUID membershipId;

    @Column(name = "event_timestamp", nullable = false)
    private Instant timestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation", nullable = false, length = 20)
    private UsageOperation operation;

    @Column(name = "units", nullable = false, precision = 19, scale = 2)
    private BigDecimal units = BigDecimal.ZERO;

    @Column(name = "units_used", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitsUsed = BigDecimal.ZERO;

    @Column(name = "available_units", precision = 19, scale = 2)
    private BigDecimal availableUnits;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, columnDefinition = "jsonb")
    private JsonNode metadata = JsonNodeFactory.instance.objectNode();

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

    public UUID getBillableMetricId() {
        return billableMetricId;
    }

    public void setBillableMetricId(UUID billableMetricId) {
        this.billableMetricId = billableMetricId;
    }

    public UUID getMembershipId() {
        return membershipId;
    }

    public void setMembershipId(UUID membershipId) {
        this.membershipId = membershipId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public UsageOperation getOperation() {
        return operation;
    }

    public void setOperation(UsageOperation operation) {
        this.operation = operation;
    }

    public BigDecimal getUnits() {
        return units;
    }

    public void setUnits(BigDecimal units) {
        this.units = units;
    }

    public BigDecimal getUnitsUsed() {
        return unitsUsed;
    }

    public void setUnitsUsed(BigDecimal unitsUsed) {
        this.unitsUsed = unitsUsed;
    }

    public BigDecimal getAvailableUnits() {
        return availableUnits;
    }

    public void setAvailableUnits(BigDecimal availableUnits) {
        this.availableUnits = availableUnits;
    }

    public JsonNode getMetadata() {
        return metadata;
    }

    public void setMetadata(JsonNode metadata) {
        this.metadata = metadata;
    }
}
