package com.subos.lottery.auth.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.auth.entity.AuthToken;

public interface AuthTokenRepository extends JpaRepository<AuthToken, UUID> {

    Optional<AuthToken> findByTokenValue(String tokenValue);

    Optional<AuthToken> findByProjectId(UUID projectId);

    boolean existsByTokenValue(String tokenValue);
}
