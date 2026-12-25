package com.subos.lottery.customer.entity;

import java.util.UUID;

import com.subos.lottery.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

@Entity
@Table(
        name = "customers",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_customers_project_external", columnNames = {"project_id", "external_id"}),
                @UniqueConstraint(name = "uk_customers_project_email", columnNames = {"project_id", "email"}),
                @UniqueConstraint(name = "uk_customers_project_referral_code", columnNames = {"project_id", "referral_code"})
        },
        indexes = {
                @Index(name = "idx_customers_project_referred_by", columnList = "project_id, referred_by_customer_id")
        }
)
public class Customer extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "external_id", nullable = false, length = 120)
    private String externalId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "referral_code", nullable = false, length = 32)
    private String referralCode;

    @Column(name = "referred_by_customer_id")
    private UUID referredByCustomerId;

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

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    public UUID getReferredByCustomerId() {
        return referredByCustomerId;
    }

    public void setReferredByCustomerId(UUID referredByCustomerId) {
        this.referredByCustomerId = referredByCustomerId;
    }

    public long getVersion() {
        return version;
    }
}
