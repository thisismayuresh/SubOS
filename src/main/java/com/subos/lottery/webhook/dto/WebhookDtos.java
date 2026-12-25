package com.subos.lottery.webhook.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import com.subos.lottery.webhook.entity.WebhookDelivery;
import com.subos.lottery.webhook.enums.DeliveryStatus;
import com.subos.lottery.webhook.enums.WebhookEventType;

public final class WebhookDtos {

    private WebhookDtos() {
    }

    public record WebhookEndpointRequest(
            @NotBlank @Size(max = 1024) String url,
            @Size(max = 255) String description,
            @NotEmpty @Size(max = 20) List<WebhookEventType> eventTypes,
            Boolean active
    ) {
    }

    public record WebhookEndpointResponse(
            UUID id,
            String url,
            String description,
            List<WebhookEventType> eventTypes,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record WebhookEndpointCreatedResponse(
            WebhookEndpointResponse endpoint,
            String secret
    ) {
    }

    public record WebhookDeliveryResponse(
            UUID id,
            UUID endpointId,
            WebhookEventType eventType,
            DeliveryStatus status,
            int attempts,
            Instant nextAttemptAt,
            Instant deliveredAt,
            Integer responseStatus,
            String lastError,
            JsonNode payload,
            Instant createdAt
    ) {

        public static WebhookDeliveryResponse from(WebhookDelivery delivery) {
            return new WebhookDeliveryResponse(
                    delivery.getId(),
                    delivery.getEndpointId(),
                    delivery.getEventType(),
                    delivery.getStatus(),
                    delivery.getAttempts(),
                    delivery.getNextAttemptAt(),
                    delivery.getDeliveredAt(),
                    delivery.getResponseStatus(),
                    delivery.getLastError(),
                    delivery.getPayload(),
                    delivery.getCreatedAt()
            );
        }
    }
}
