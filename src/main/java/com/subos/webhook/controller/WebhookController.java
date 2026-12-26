package com.subos.webhook.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.subos.common.api.PageResponse;
import com.subos.common.security.ApiPrincipal;
import com.subos.common.security.AuthenticatedApi;
import com.subos.webhook.dto.WebhookDtos.WebhookDeliveryResponse;
import com.subos.webhook.dto.WebhookDtos.WebhookEndpointCreatedResponse;
import com.subos.webhook.dto.WebhookDtos.WebhookEndpointRequest;
import com.subos.webhook.dto.WebhookDtos.WebhookEndpointResponse;

import jakarta.validation.Valid;
import com.subos.webhook.service.WebhookService;

@AuthenticatedApi
@RestController
@RequestMapping("/webhooks")
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping
    public ResponseEntity<WebhookEndpointCreatedResponse> createEndpoint(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody WebhookEndpointRequest request
    ) {
        WebhookEndpointCreatedResponse response = webhookService.createEndpoint(principal.projectId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/webhooks/{endpointId}")
                .buildAndExpand(response.endpoint().id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<WebhookEndpointResponse> listEndpoints(@AuthenticationPrincipal ApiPrincipal principal) {
        return webhookService.listEndpoints(principal.projectId());
    }

    @GetMapping("/{endpointId}")
    public WebhookEndpointResponse getEndpoint(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID endpointId
    ) {
        return webhookService.getEndpoint(principal.projectId(), endpointId);
    }

    @PutMapping("/{endpointId}")
    public WebhookEndpointResponse updateEndpoint(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID endpointId,
            @Valid @RequestBody WebhookEndpointRequest request
    ) {
        return webhookService.updateEndpoint(principal.projectId(), endpointId, request);
    }

    @DeleteMapping("/{endpointId}")
    public ResponseEntity<Void> deleteEndpoint(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID endpointId
    ) {
        webhookService.deleteEndpoint(principal.projectId(), endpointId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/deliveries")
    public PageResponse<WebhookDeliveryResponse> listDeliveries(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return webhookService.listDeliveries(principal.projectId(), offset, limit);
    }

    @PostMapping("/deliveries/{deliveryId}/redeliver")
    public WebhookDeliveryResponse redeliver(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID deliveryId
    ) {
        return webhookService.redeliver(principal.projectId(), deliveryId);
    }
}
