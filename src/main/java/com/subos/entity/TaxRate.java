package com.subos.entity;

import java.math.BigDecimal;
import java.util.UUID;

import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
        name = "tax_rates",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_tax_rates_project_currency",
                columnNames = {"project_id", "currency"}
        )
)
public class TaxRate extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "label", nullable = false, length = 120)
    private String label;

    @Column(name = "percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentage = BigDecimal.ZERO;
}
