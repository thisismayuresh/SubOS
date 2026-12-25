package com.subos.lottery.webhook.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.common.api.OffsetPageRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.config.AppProperties;
import com.subos.lottery.webhook.dto.WebhookDtos.WebhookDeliveryResponse;
import com.subos.lottery.webhook.dto.WebhookDtos.WebhookEndpointCreatedResponse;
import com.subos.lottery.webhook.dto.WebhookDtos.WebhookEndpointRequest;
import com.subos.lottery.webhook.dto.WebhookDtos.WebhookEndpointResponse;
import com.subos.lottery.webhook.entity.WebhookDelivery;
import com.subos.lottery.webhook.entity.WebhookEndpoint;
import com.subos.lottery.webhook.enums.DeliveryStatus;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.repository.WebhookDeliveryRepository;
import com.subos.lottery.webhook.repository.WebhookEndpointRepository;

@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final String SIGNATURE_HEADER = "X-Subos-Signature";

    private final WebhookEndpointRepository endpointRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RestClient webhookRestClient;
    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public WebhookService(
            WebhookEndpointRepository endpointRepository,
            WebhookDeliveryRepository deliveryRepository,
            ObjectMapper objectMapper,
            Clock clock,
            RestClient webhookRestClient,
            AppProperties appProperties
    ) {
        this.endpointRepository = endpointRepository;
        this.deliveryRepository = deliveryRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.webhookRestClient = webhookRestClient;
        this.appProperties = appProperties;
    }

    @Transactional
    public WebhookEndpointCreatedResponse createEndpoint(UUID projectId, WebhookEndpointRequest request) {
        String url = normalizeUrl(request.url());
        if (endpointRepository.existsByProjectIdAndUrl(projectId, url)) {
            throw new ConflictException("A webhook endpoint with this URL already exists.");
        }
        String secret = generateSecret();

        WebhookEndpoint endpoint = new WebhookEndpoint();
        endpoint.setProjectId(projectId);
        endpoint.setUrl(url);
        endpoint.setDescription(trimToNull(request.description()));
        endpoint.setSecret(secret);
        endpoint.setActive(request.active() == null || request.active());
        endpoint.setEventTypes(serializeEventTypes(request.eventTypes()));
        WebhookEndpoint saved = endpointRepository.save(endpoint);
        return new WebhookEndpointCreatedResponse(toResponse(saved), secret);
    }

    @Transactional(readOnly = true)
    public List<WebhookEndpointResponse> listEndpoints(UUID projectId) {
        return endpointRepository.findAllByProjectIdOrderByCreatedAtAsc(projectId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public WebhookEndpointResponse getEndpoint(UUID projectId, UUID endpointId) {
        return toResponse(requireEndpoint(projectId, endpointId));
    }

    @Transactional
    public WebhookEndpointResponse updateEndpoint(UUID projectId, UUID endpointId, WebhookEndpointRequest request) {
        WebhookEndpoint endpoint = requireEndpoint(projectId, endpointId);
        String url = normalizeUrl(request.url());
        if (endpointRepository.existsByProjectIdAndUrlAndIdNot(projectId, url, endpointId)) {
            throw new ConflictException("A webhook endpoint with this URL already exists.");
        }
        endpoint.setUrl(url);
        endpoint.setDescription(trimToNull(request.description()));
        if (request.active() != null) {
            endpoint.setActive(request.active());
        }
        if (request.eventTypes() != null && !request.eventTypes().isEmpty()) {
            endpoint.setEventTypes(serializeEventTypes(request.eventTypes()));
        }
        return toResponse(endpointRepository.save(endpoint));
    }

    @Transactional
    public void deleteEndpoint(UUID projectId, UUID endpointId) {
        WebhookEndpoint endpoint = requireEndpoint(projectId, endpointId);
        endpointRepository.delete(endpoint);
    }

    @Transactional(readOnly = true)
    public PageResponse<WebhookDeliveryResponse> listDeliveries(UUID projectId, int offset, int limit) {
        Page<WebhookDelivery> page = deliveryRepository.findAllByProjectIdOrderByCreatedAtDesc(
                projectId,
                OffsetPageRequest.of(offset, limit)
        );
        return PageResponse.of(
                page.getContent().stream().map(WebhookDeliveryResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional
    public WebhookDeliveryResponse redeliver(UUID projectId, UUID deliveryId) {
        WebhookDelivery delivery = deliveryRepository.findByIdAndProjectId(deliveryId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook delivery not found: " + deliveryId));
        if (!endpointRepository.existsById(delivery.getEndpointId())) {
            throw new ConflictException("Cannot redeliver: the webhook endpoint no longer exists.");
        }
        delivery.setStatus(DeliveryStatus.PENDING);
        delivery.setAttempts(0);
        delivery.setNextAttemptAt(Instant.now(clock));
        delivery.setDeliveredAt(null);
        delivery.setResponseStatus(null);
        delivery.setLastError(null);
        return WebhookDeliveryResponse.from(deliveryRepository.save(delivery));
    }

    @Transactional
    public void enqueue(UUID projectId, WebhookEventType eventType, Object payload) {
        JsonNode payloadNode = payload instanceof JsonNode node
                ? node.deepCopy()
                : objectMapper.valueToTree(payload);
        Instant now = Instant.now(clock);
        List<WebhookDelivery> deliveries = new ArrayList<>();
        for (WebhookEndpoint endpoint : endpointRepository.findAllByProjectIdAndActiveTrue(projectId)) {
            if (!subscribesTo(endpoint, eventType)) {
                continue;
            }
            WebhookDelivery delivery = new WebhookDelivery();
            delivery.setProjectId(projectId);
            delivery.setEndpointId(endpoint.getId());
            delivery.setEventType(eventType);
            delivery.setPayload(payloadNode.deepCopy());
            delivery.setStatus(DeliveryStatus.PENDING);
            delivery.setAttempts(0);
            delivery.setNextAttemptAt(now);
            deliveries.add(delivery);
        }
        if (!deliveries.isEmpty()) {
            deliveryRepository.saveAll(deliveries);
        }
    }

    public void deliverDue() {
        Instant now = Instant.now(clock);
        List<WebhookDelivery> due = deliveryRepository
                .findTop100ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(DeliveryStatus.PENDING, now);
        for (WebhookDelivery delivery : due) {
            deliverOne(delivery);
        }
    }

    private void deliverOne(WebhookDelivery delivery) {
        WebhookEndpoint endpoint = endpointRepository.findById(delivery.getEndpointId()).orElse(null);
        if (endpoint == null) {
            markTerminalFailure(delivery, null, "Webhook endpoint no longer exists.");
            return;
        }

        String body;
        try {
            body = serializeEnvelope(delivery);
        } catch (JsonProcessingException exception) {
            markTerminalFailure(delivery, null, "Unable to serialize webhook payload.");
            log.error("Unable to serialize webhook delivery {}", delivery.getId(), exception);
            return;
        }

        String timestamp = String.valueOf(Instant.now(clock).getEpochSecond());
        String signature = sign(endpoint.getSecret(), timestamp + "." + body);
        Instant attemptTime = Instant.now(clock);
        try {
            ResponseEntity<Void> response = webhookRestClient.post()
                    .uri(endpoint.getUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Subos-Event", delivery.getEventType().name())
                    .header("X-Subos-Delivery", delivery.getId().toString())
                    .header("X-Subos-Timestamp", timestamp)
                    .header("X-Subos-Attempt", String.valueOf(delivery.getAttempts() + 1))
                    .header(SIGNATURE_HEADER, "sha256=" + signature)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            delivery.setAttempts(delivery.getAttempts() + 1);
            delivery.setStatus(DeliveryStatus.SUCCESS);
            delivery.setDeliveredAt(Instant.now(clock));
            delivery.setResponseStatus(response.getStatusCode().value());
            delivery.setLastError(null);
            deliveryRepository.save(delivery);
        } catch (RestClientResponseException exception) {
            recordFailure(delivery, exception.getStatusCode().value(), exception.getMessage(), attemptTime);
        } catch (Exception exception) {
            recordFailure(delivery, null, exception.getMessage(), attemptTime);
        }
    }

    private void recordFailure(WebhookDelivery delivery, Integer status, String message, Instant now) {
        int attempts = delivery.getAttempts() + 1;
        delivery.setAttempts(attempts);
        delivery.setResponseStatus(status);
        delivery.setLastError(truncate(message == null ? "Webhook delivery failed." : message, 1000));
        if (attempts >= MAX_ATTEMPTS) {
            delivery.setStatus(DeliveryStatus.FAILED);
            delivery.setNextAttemptAt(now);
        } else {
            delivery.setStatus(DeliveryStatus.PENDING);
            long delaySeconds = Math.min(3600L, 30L * (1L << (attempts - 1)));
            delivery.setNextAttemptAt(now.plus(Duration.ofSeconds(delaySeconds)));
        }
        deliveryRepository.save(delivery);
        log.warn(
                "Webhook delivery {} failed on attempt {} (status={}): {}",
                delivery.getId(),
                attempts,
                status,
                delivery.getLastError()
        );
    }

    private void markTerminalFailure(WebhookDelivery delivery, Integer status, String message) {
        delivery.setAttempts(delivery.getAttempts() + 1);
        delivery.setStatus(DeliveryStatus.FAILED);
        delivery.setResponseStatus(status);
        delivery.setLastError(truncate(message, 1000));
        delivery.setNextAttemptAt(Instant.now(clock));
        deliveryRepository.save(delivery);
    }

    private String serializeEnvelope(WebhookDelivery delivery) throws JsonProcessingException {
        ObjectNode envelope = objectMapper.createObjectNode();
        envelope.put("id", delivery.getId().toString());
        envelope.put("type", delivery.getEventType().name());
        envelope.put("createdAt", delivery.getCreatedAt() == null
                ? Instant.now(clock).toString()
                : delivery.getCreatedAt().toString());
        envelope.set("data", delivery.getPayload());
        return objectMapper.writeValueAsString(envelope);
    }

    private String sign(String secret, String signedPayload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] signatureBytes = mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(signatureBytes.length * 2);
            for (byte value : signatureBytes) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to compute webhook signature.", exception);
        }
    }

    private WebhookEndpoint requireEndpoint(UUID projectId, UUID endpointId) {
        return endpointRepository.findByIdAndProjectId(endpointId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook endpoint not found: " + endpointId));
    }

    private JsonNode serializeEventTypes(List<WebhookEventType> eventTypes) {
        if (eventTypes == null || eventTypes.isEmpty()) {
            throw new ValidationException("At least one webhook event type is required.");
        }
        Set<WebhookEventType> uniqueTypes = new LinkedHashSet<>(eventTypes);
        ArrayNode array = objectMapper.createArrayNode();
        for (WebhookEventType eventType : uniqueTypes) {
            if (eventType == null) {
                throw new ValidationException("Webhook event types must not contain null values.");
            }
            array.add(eventType.name());
        }
        return array;
    }

    private boolean subscribesTo(WebhookEndpoint endpoint, WebhookEventType eventType) {
        JsonNode typesNode = endpoint.getEventTypes();
        if (typesNode == null || !typesNode.isArray()) {
            return false;
        }
        for (JsonNode typeNode : typesNode) {
            if (typeNode.isTextual() && eventType.name().equals(typeNode.asText())) {
                return true;
            }
        }
        return false;
    }

    private List<WebhookEventType> readEventTypes(JsonNode typesNode) {
        List<WebhookEventType> result = new ArrayList<>();
        if (typesNode == null || !typesNode.isArray()) {
            return result;
        }
        EnumSet<WebhookEventType> knownTypes = EnumSet.allOf(WebhookEventType.class);
        for (JsonNode node : typesNode) {
            if (!node.isTextual()) {
                continue;
            }
            try {
                WebhookEventType type = WebhookEventType.valueOf(node.asText());
                if (knownTypes.contains(type)) {
                    result.add(type);
                }
            } catch (IllegalArgumentException ignored) {
                log.warn("Ignoring unknown webhook event type stored in endpoint configuration: {}", node.asText());
            }
        }
        return result;
    }

    private WebhookEndpointResponse toResponse(WebhookEndpoint endpoint) {
        return new WebhookEndpointResponse(
                endpoint.getId(),
                endpoint.getUrl(),
                endpoint.getDescription(),
                readEventTypes(endpoint.getEventTypes()),
                endpoint.isActive(),
                endpoint.getCreatedAt(),
                endpoint.getUpdatedAt()
        );
    }

    private String normalizeUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new ValidationException("Webhook URL is required.");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 1024) {
            throw new ValidationException("Webhook URL must not exceed 1024 characters.");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException exception) {
            throw new ValidationException("Webhook URL is invalid.");
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new ValidationException("Webhook URL must use http or https.");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new ValidationException("Webhook URL must include a host.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new ValidationException("Webhook URL must not contain embedded credentials.");
        }
        return uri.toString();
    }

    private String generateSecret() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
