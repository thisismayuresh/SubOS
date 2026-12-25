package com.subos.lottery.webhook.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.webhook.entity.WebhookEndpoint;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, UUID> {

    List<WebhookEndpoint> findAllByProjectIdOrderByCreatedAtAsc(UUID projectId);

    List<WebhookEndpoint> findAllByProjectIdAndActiveTrue(UUID projectId);

    Optional<WebhookEndpoint> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<WebhookEndpoint> findByProjectIdAndUrl(UUID projectId, String url);

    boolean existsByProjectIdAndUrl(UUID projectId, String url);

    boolean existsByProjectIdAndUrlAndIdNot(UUID projectId, String url, UUID id);
}
