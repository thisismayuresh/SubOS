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
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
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
}
