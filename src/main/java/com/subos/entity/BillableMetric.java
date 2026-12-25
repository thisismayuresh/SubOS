package com.subos.entity;

import java.util.UUID;

import com.subos.billablemetric.enums.ChargeModel;
import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "billable_metrics",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_billable_metrics_project_code",
                columnNames = {"project_id", "code"}
        )
)
public class BillableMetric extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "code", nullable = false, length = 80)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ChargeModel type = ChargeModel.FIXED;

    @Column(name = "invoiceable", nullable = false)
    private boolean invoiceable = true;

    @Column(name = "aggregation_property", length = 120)
    private String aggregationProperty;

    @Column(name = "reset_on_renewal", nullable = false)
    private boolean resetOnRenewal = true;

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public void setProjectId(UUID projectId) {
        this.projectId = projectId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public ChargeModel getType() {
        return type;
    }

    public void setType(ChargeModel type) {
        this.type = type;
    }

    public boolean isInvoiceable() {
        return invoiceable;
    }

    public void setInvoiceable(boolean invoiceable) {
        this.invoiceable = invoiceable;
    }

    public String getAggregationProperty() {
        return aggregationProperty;
    }

    public void setAggregationProperty(String aggregationProperty) {
        this.aggregationProperty = aggregationProperty;
    }

    public boolean isResetOnRenewal() {
        return resetOnRenewal;
    }

    public void setResetOnRenewal(boolean resetOnRenewal) {
        this.resetOnRenewal = resetOnRenewal;
    }
}
