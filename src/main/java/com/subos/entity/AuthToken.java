package com.subos.entity;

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
        name = "auth_tokens",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_auth_tokens_project", columnNames = "project_id"),
                @UniqueConstraint(name = "uk_auth_tokens_value", columnNames = "token_value")
        }
)
public class AuthToken extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "token_value", nullable = false, length = 255)
    private String tokenValue;
}
