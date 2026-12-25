package com.subos.lottery.webhook.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.webhook.entity.WebhookDelivery;
import com.subos.lottery.webhook.enums.DeliveryStatus;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {

    List<WebhookDelivery> findTop100ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            DeliveryStatus status,
            Instant now
    );

    Page<WebhookDelivery> findAllByProjectIdOrderByCreatedAtDesc(UUID projectId, Pageable pageable);

    Optional<WebhookDelivery> findByIdAndProjectId(UUID id, UUID projectId);

    boolean existsByEndpointId(UUID endpointId);
}
