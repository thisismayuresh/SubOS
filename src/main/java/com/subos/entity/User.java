package com.subos.entity;

import java.util.UUID;

import com.subos.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_project_external", columnNames = {"project_id", "external_id"}),
                @UniqueConstraint(name = "uk_users_project_email", columnNames = {"project_id", "email"}),
                @UniqueConstraint(name = "uk_users_project_referral_code", columnNames = {"project_id", "referral_code"})
        },
        indexes = {
                @Index(name = "idx_users_project_referred_by", columnList = "project_id, referred_by_user_id")
        }
)
public class User extends AuditableEntity {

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

    @Column(name = "referred_by_user_id")
    private UUID referredByUserId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;
}
