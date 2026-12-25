package com.subos.lottery.plans.entity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.subos.lottery.common.persistence.AuditableEntity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import com.subos.lottery.plans.enums.PaymentMode;
import com.subos.lottery.plans.enums.PlanInterval;
import com.subos.lottery.plans.enums.PlanKind;

@Entity
@Table(
        name = "plans",
        uniqueConstraints = @UniqueConstraint(name = "uk_plans_project_code", columnNames = {"project_id", "code"})
)
public class Plan extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "code", nullable = false, length = 80)
    private String code;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "fixed_cost", nullable = false, precision = 19, scale = 2)
    private BigDecimal fixedCost = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode paymentMode = PaymentMode.RECURRING;

    @Enumerated(EnumType.STRING)
    @Column(name = "interval_type", length = 20)
    private PlanInterval interval;

    @Column(name = "interval_count", nullable = false)
    private int intervalCount = 1;

    @Column(name = "trial_days")
    private Integer trialDays;

    @Column(name = "due_days", nullable = false)
    private int dueDays = 0;

    @Column(name = "success_redirect_url", length = 512)
    private String successRedirectUrl;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_kind", nullable = false, length = 20)
    private PlanKind planKind = PlanKind.MEMBERSHIP;

    @Column(name = "entries_per_purchase", nullable = false)
    private int entriesPerPurchase = 0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "meta", nullable = false, columnDefinition = "jsonb")
    private JsonNode meta = JsonNodeFactory.instance.objectNode();

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<Charge> charges = new ArrayList<>();

    public void addCharge(Charge charge) {
        charges.add(charge);
        charge.setPlan(this);
    }

    public void removeCharge(Charge charge) {
        charges.remove(charge);
        charge.setPlan(null);
    }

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

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getFixedCost() {
        return fixedCost;
    }

    public void setFixedCost(BigDecimal fixedCost) {
        this.fixedCost = fixedCost;
    }

    public PaymentMode getPaymentMode() {
        return paymentMode;
    }

    public void setPaymentMode(PaymentMode paymentMode) {
        this.paymentMode = paymentMode;
    }

    public PlanInterval getInterval() {
        return interval;
    }

    public void setInterval(PlanInterval interval) {
        this.interval = interval;
    }

    public int getIntervalCount() {
        return intervalCount;
    }

    public void setIntervalCount(int intervalCount) {
        this.intervalCount = intervalCount;
    }

    public Integer getTrialDays() {
        return trialDays;
    }

    public void setTrialDays(Integer trialDays) {
        this.trialDays = trialDays;
    }

    public int getDueDays() {
        return dueDays;
    }

    public void setDueDays(int dueDays) {
        this.dueDays = dueDays;
    }

    public String getSuccessRedirectUrl() {
        return successRedirectUrl;
    }

    public void setSuccessRedirectUrl(String successRedirectUrl) {
        this.successRedirectUrl = successRedirectUrl;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public void setDefault(boolean aDefault) {
        isDefault = aDefault;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public PlanKind getPlanKind() {
        return planKind;
    }

    public void setPlanKind(PlanKind planKind) {
        this.planKind = planKind;
    }

    public int getEntriesPerPurchase() {
        return entriesPerPurchase;
    }

    public void setEntriesPerPurchase(int entriesPerPurchase) {
        this.entriesPerPurchase = entriesPerPurchase;
    }

    public JsonNode getMeta() {
        return meta;
    }

    public void setMeta(JsonNode meta) {
        this.meta = meta;
    }

    public List<Charge> getCharges() {
        return charges;
    }
}
