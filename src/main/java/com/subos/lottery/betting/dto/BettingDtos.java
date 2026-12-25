package com.subos.lottery.betting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.subos.lottery.betting.entity.Bet;
import com.subos.lottery.betting.enums.BetEventStatus;
import com.subos.lottery.betting.enums.BetSelectionResult;
import com.subos.lottery.betting.enums.BetStatus;

public final class BettingDtos {

    private BettingDtos() {
    }

    public record CreateBetEventRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 1000) String description,
            @NotNull @Future Instant startsAt,
            @NotEmpty @Size(max = 50) List<@Valid CreateMarketRequest> markets
    ) {
    }

    public record CreateMarketRequest(
            @NotBlank @Size(max = 200) String name,
            @NotEmpty @Size(max = 50) List<@Valid CreateSelectionRequest> selections
    ) {
    }

    public record CreateSelectionRequest(
            @NotBlank @Size(max = 200) String name,
            @NotNull @DecimalMin(value = "0.0001") BigDecimal odds
    ) {
    }

    public record UpdateBetEventRequest(
            @Size(max = 200) String name,
            @Size(max = 1000) String description,
            Instant startsAt,
            BetEventStatus status
    ) {
    }

    public record UpdateSelectionOddsRequest(
            @NotNull @DecimalMin(value = "0.0001") BigDecimal odds
    ) {
    }

    public record SettleBetEventRequest(
            @NotEmpty Map<@NotNull UUID, @NotNull BetSelectionResult> results
    ) {
    }

    public record PlaceBetRequest(
            @NotBlank @Size(max = 120) String externalId,
            @NotNull UUID eventId,
            @NotNull UUID selectionId,
            @NotNull @DecimalMin(value = "0.01") BigDecimal stakeUnits
    ) {
    }

    public record BetSelectionResponse(
            UUID id,
            UUID marketId,
            String name,
            BigDecimal odds,
            BetSelectionResult result,
            boolean active
    ) {
    }

    public record BetMarketResponse(
            UUID id,
            UUID eventId,
            String name,
            int sortOrder,
            List<BetSelectionResponse> selections
    ) {
    }

    public record BetEventResponse(
            UUID id,
            UUID projectId,
            String name,
            String description,
            Instant startsAt,
            BetEventStatus status,
            Instant settledAt,
            Instant canceledAt,
            List<BetMarketResponse> markets,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record BetResponse(
            UUID id,
            UUID projectId,
            UUID customerId,
            UUID eventId,
            String eventName,
            UUID marketId,
            String marketName,
            UUID selectionId,
            String selectionName,
            BigDecimal stakeUnits,
            BigDecimal odds,
            BigDecimal potentialPayout,
            BetStatus status,
            UUID holdLedgerEntryId,
            UUID settlementLedgerEntryId,
            Instant placedAt,
            Instant settledAt,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static BetResponse from(Bet bet) {
            return new BetResponse(
                    bet.getId(),
                    bet.getProjectId(),
                    bet.getCustomerId(),
                    bet.getEventId(),
                    bet.getEventName(),
                    bet.getMarketId(),
                    bet.getMarketName(),
                    bet.getSelectionId(),
                    bet.getSelectionName(),
                    bet.getStakeUnits(),
                    bet.getOdds(),
                    bet.getPotentialPayout(),
                    bet.getStatus(),
                    bet.getHoldLedgerEntryId(),
                    bet.getSettlementLedgerEntryId(),
                    bet.getPlacedAt(),
                    bet.getSettledAt(),
                    bet.getCreatedAt(),
                    bet.getUpdatedAt()
            );
        }
    }

    public record PlaceBetResponse(
            BetResponse bet,
            WalletBalanceResponse wallet,
            boolean replayed
    ) {
    }

    public record SettleBetEventResponse(
            UUID eventId,
            BetEventStatus status,
            int totalBets,
            int wonBets,
            int lostBets,
            int voidBets,
            BigDecimal totalPayout,
            Instant settledAt,
            BetEventResponse event
    ) {
    }

    public record BetPlacedRealtime(
            UUID betId,
            UUID eventId,
            UUID marketId,
            UUID selectionId,
            BigDecimal stakeUnits,
            BigDecimal odds,
            BigDecimal potentialPayout,
            Instant placedAt
    ) {
    }
}
