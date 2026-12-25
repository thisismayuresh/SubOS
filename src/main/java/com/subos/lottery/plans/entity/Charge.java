package com.subos.lottery.plans.entity;

import java.math.BigDecimal;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.lottery.billablemetric.entity.BillableMetric;
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "charges",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_charges_plan_metric",
                columnNames = {"plan_id", "billable_metric_id"}
        )
)
public class Charge extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "billable_metric_id", nullable = false)
    private BillableMetric billableMetric;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_model", nullable = false, length = 30)
    private ChargeModel chargeModel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "properties", nullable = false, columnDefinition = "jsonb")
    private JsonNode properties = JsonNodeFactory.instance.objectNode();

    @Column(name = "grace_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal gracePercentage = BigDecimal.ZERO;

    public UUID getId() {
        return id;
    }

    public Plan getPlan() {
        return plan;
    }

    public void setPlan(Plan plan) {
        this.plan = plan;
    }

    public BillableMetric getBillableMetric() {
        return billableMetric;
    }

    public void setBillableMetric(BillableMetric billableMetric) {
        this.billableMetric = billableMetric;
    }

    public ChargeModel getChargeModel() {
        return chargeModel;
    }

    public void setChargeModel(ChargeModel chargeModel) {
        this.chargeModel = chargeModel;
    }

    public JsonNode getProperties() {
        return properties;
    }

    public void setProperties(JsonNode properties) {
        this.properties = properties;
    }

    public BigDecimal getGracePercentage() {
        return gracePercentage;
    }

    public void setGracePercentage(BigDecimal gracePercentage) {
        this.gracePercentage = gracePercentage;
    }
}
