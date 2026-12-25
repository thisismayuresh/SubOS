package com.subos.lottery.betting.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.subos.lottery.common.api.ApiPaths;
import com.subos.lottery.betting.dto.BettingDtos.BetEventResponse;
import com.subos.lottery.betting.dto.BettingDtos.BetResponse;
import com.subos.lottery.betting.dto.BettingDtos.BetSelectionResponse;
import com.subos.lottery.betting.dto.BettingDtos.CreateBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.PlaceBetRequest;
import com.subos.lottery.betting.dto.BettingDtos.PlaceBetResponse;
import com.subos.lottery.betting.dto.BettingDtos.SettleBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.SettleBetEventResponse;
import com.subos.lottery.betting.dto.BettingDtos.UpdateBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.UpdateSelectionOddsRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.security.ApiPrincipal;

import jakarta.validation.Valid;
import com.subos.lottery.betting.enums.BetEventStatus;
import com.subos.lottery.betting.service.BettingService;

@RestController
@RequestMapping(ApiPaths.V1 + "/betting")
public class BettingController {

    private final BettingService bettingService;

    public BettingController(BettingService bettingService) {
        this.bettingService = bettingService;
    }

    @PostMapping("/events")
    public ResponseEntity<BetEventResponse> createEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @Valid @RequestBody CreateBetEventRequest request
    ) {
        BetEventResponse response = bettingService.createEvent(principal.projectId(), request);
        URI location = URI.create(ApiPaths.V1 + "/betting/events/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/events")
    public PageResponse<BetEventResponse> listEvents(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestParam(required = false) BetEventStatus status,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return bettingService.listEvents(principal.projectId(), status, offset, limit);
    }

    @GetMapping("/events/{eventId}")
    public BetEventResponse getEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID eventId
    ) {
        return bettingService.getEvent(principal.projectId(), eventId);
    }

    @PutMapping("/events/{eventId}")
    public BetEventResponse updateEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID eventId,
            @Valid @RequestBody UpdateBetEventRequest request
    ) {
        return bettingService.updateEvent(principal.projectId(), eventId, request);
    }

    @PutMapping("/events/{eventId}/selections/{selectionId}/odds")
    public BetSelectionResponse updateSelectionOdds(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID eventId,
            @PathVariable UUID selectionId,
            @Valid @RequestBody UpdateSelectionOddsRequest request
    ) {
        return bettingService.updateSelectionOdds(
                principal.projectId(),
                eventId,
                selectionId,
                request
        );
    }

    @PostMapping("/events/{eventId}/settle")
    public SettleBetEventResponse settleEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID eventId,
            @Valid @RequestBody SettleBetEventRequest request
    ) {
        return bettingService.settleEvent(principal.projectId(), eventId, request);
    }

    @PostMapping("/events/{eventId}/cancel")
    public BetEventResponse cancelEvent(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID eventId
    ) {
        return bettingService.cancelEvent(principal.projectId(), eventId);
    }

    @PostMapping("/bets")
    public ResponseEntity<PlaceBetResponse> placeBet(
            @AuthenticationPrincipal ApiPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PlaceBetRequest request
    ) {
        PlaceBetResponse response = bettingService.placeBet(
                principal.projectId(),
                request,
                idempotencyKey
        );
        HttpStatus status = response.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/bets/{betId}")
    public BetResponse getBet(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable UUID betId
    ) {
        return bettingService.getBet(principal.projectId(), betId);
    }

    @GetMapping({"/customers/{externalId}/bets", "/bets/customer/{externalId}"})
    public PageResponse<BetResponse> listCustomerBets(
            @AuthenticationPrincipal ApiPrincipal principal,
            @PathVariable String externalId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return bettingService.listCustomerBets(
                principal.projectId(),
                externalId,
                offset,
                limit
        );
    }
}
