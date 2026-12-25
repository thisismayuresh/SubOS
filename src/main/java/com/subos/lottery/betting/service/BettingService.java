package com.subos.lottery.betting.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.lottery.betting.dto.BettingDtos.BetEventResponse;
import com.subos.lottery.betting.dto.BettingDtos.BetMarketResponse;
import com.subos.lottery.betting.dto.BettingDtos.BetPlacedRealtime;
import com.subos.lottery.betting.dto.BettingDtos.BetResponse;
import com.subos.lottery.betting.dto.BettingDtos.BetSelectionResponse;
import com.subos.lottery.betting.dto.BettingDtos.CreateBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.CreateMarketRequest;
import com.subos.lottery.betting.dto.BettingDtos.CreateSelectionRequest;
import com.subos.lottery.betting.dto.BettingDtos.PlaceBetRequest;
import com.subos.lottery.betting.dto.BettingDtos.PlaceBetResponse;
import com.subos.lottery.betting.dto.BettingDtos.SettleBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.SettleBetEventResponse;
import com.subos.lottery.betting.dto.BettingDtos.UpdateBetEventRequest;
import com.subos.lottery.betting.dto.BettingDtos.UpdateSelectionOddsRequest;
import com.subos.lottery.common.api.OffsetPageRequest;
import com.subos.lottery.common.api.PageResponse;
import com.subos.lottery.common.exception.BettingOperationException;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.realtime.RealtimePublisher;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.config.AppProperties;
import com.subos.lottery.config.AppProperties.Betting;
import com.subos.lottery.customer.entity.Customer;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.wallet.dto.WalletDtos.WalletBalanceResponse;
import com.subos.lottery.wallet.dto.WalletDtos.WalletMutationResponse;
import com.subos.lottery.wallet.service.WalletService;
import com.subos.lottery.wallet.enums.WalletTransactionType;
import com.subos.lottery.webhook.enums.WebhookEventType;
import com.subos.lottery.webhook.service.WebhookService;
import com.subos.lottery.betting.entity.Bet;
import com.subos.lottery.betting.entity.BetEvent;
import com.subos.lottery.betting.entity.BetMarket;
import com.subos.lottery.betting.entity.BetSelection;
import com.subos.lottery.betting.enums.BetEventStatus;
import com.subos.lottery.betting.enums.BetSelectionResult;
import com.subos.lottery.betting.enums.BetStatus;
import com.subos.lottery.betting.repository.BetEventRepository;
import com.subos.lottery.betting.repository.BetMarketRepository;
import com.subos.lottery.betting.repository.BetRepository;
import com.subos.lottery.betting.repository.BetSelectionRepository;

@Service
public class BettingService {

    private static final Betting DEFAULT_BETTING = new Betting(
            BigDecimal.ONE,
            new BigDecimal("100000"),
            new BigDecimal("1000000"),
            50,
            new BigDecimal("1.01"),
            new BigDecimal("1000"),
            200,
            "subos-betting-realtime"
    );

    private final BetEventRepository betEventRepository;
    private final BetMarketRepository betMarketRepository;
    private final BetSelectionRepository betSelectionRepository;
    private final BetRepository betRepository;
    private final CustomerRepository customerRepository;
    private final WalletService walletService;
    private final WebhookService webhookService;
    private final RealtimePublisher realtimePublisher;
    private final AppProperties appProperties;
    private final Clock clock;

    public BettingService(
            BetEventRepository betEventRepository,
            BetMarketRepository betMarketRepository,
            BetSelectionRepository betSelectionRepository,
            BetRepository betRepository,
            CustomerRepository customerRepository,
            WalletService walletService,
            WebhookService webhookService,
            RealtimePublisher realtimePublisher,
            AppProperties appProperties,
            Clock clock
    ) {
        this.betEventRepository = betEventRepository;
        this.betMarketRepository = betMarketRepository;
        this.betSelectionRepository = betSelectionRepository;
        this.betRepository = betRepository;
        this.customerRepository = customerRepository;
        this.walletService = walletService;
        this.webhookService = webhookService;
        this.realtimePublisher = realtimePublisher;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    @Transactional
    public BetEventResponse createEvent(UUID projectId, CreateBetEventRequest request) {
        Instant now = Instant.now(clock);
        if (request.startsAt() == null || !request.startsAt().isAfter(now)) {
            throw new ValidationException("startsAt must be in the future.");
        }
        if (request.markets() == null || request.markets().isEmpty()) {
            throw new ValidationException("At least one betting market is required.");
        }
        String name = requireText(request.name(), "name");

        BetEvent event = new BetEvent();
        event.setProjectId(projectId);
        event.setName(name);
        event.setDescription(trimToNull(request.description()));
        event.setStartsAt(request.startsAt());
        event.setStatus(BetEventStatus.OPEN);
        BetEvent savedEvent = betEventRepository.save(event);

        int marketIndex = 0;
        for (CreateMarketRequest marketRequest : request.markets()) {
            String marketName = requireText(marketRequest.name(), "market.name");
            if (marketRequest.selections() == null || marketRequest.selections().isEmpty()) {
                throw new ValidationException("Market '" + marketName + "' must include at least one selection.");
            }
            BetMarket market = new BetMarket();
            market.setEventId(savedEvent.getId());
            market.setName(marketName);
            market.setSortOrder(marketIndex++);
            BetMarket savedMarket = betMarketRepository.save(market);

            List<BetSelection> selections = new ArrayList<>();
            for (CreateSelectionRequest selectionRequest : marketRequest.selections()) {
                String selectionName = requireText(selectionRequest.name(), "selection.name");
                BigDecimal odds = normalizeOdds(selectionRequest.odds());
                BetSelection selection = new BetSelection();
                selection.setMarketId(savedMarket.getId());
                selection.setName(selectionName);
                selection.setOdds(odds);
                selection.setResult(BetSelectionResult.PENDING);
                selection.setActive(true);
                selections.add(selection);
            }
            betSelectionRepository.saveAll(selections);
        }

        BetEventResponse response = buildEventResponse(savedEvent);
        publishEventUpdated(response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<BetEventResponse> listEvents(
            UUID projectId,
            BetEventStatus status,
            int offset,
            int limit
    ) {
        OffsetPageRequest pageable = OffsetPageRequest.of(
                offset,
                limit,
                Sort.by(Sort.Direction.ASC, "startsAt")
        );
        Page<BetEvent> page = status == null
                ? betEventRepository.findAllByProjectId(projectId, pageable)
                : betEventRepository.findAllByProjectIdAndStatus(projectId, status, pageable);
        return PageResponse.of(
                page.getContent().stream().map(this::buildEventResponse).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional(readOnly = true)
    public BetEventResponse getEvent(UUID projectId, UUID eventId) {
        return buildEventResponse(requireEvent(projectId, eventId));
    }

    @Transactional
    public BetEventResponse updateEvent(UUID projectId, UUID eventId, UpdateBetEventRequest request) {
        BetEvent event = lockEvent(projectId, eventId);
        if (isTerminal(event.getStatus())) {
            throw new ConflictException("Cannot update an event that is already settled or canceled.");
        }
        String nextName = request.name() == null ? event.getName() : requireText(request.name(), "name");
        String nextDescription = request.description() == null
                ? event.getDescription()
                : trimToNull(request.description());
        Instant nextStartsAt = request.startsAt() == null ? event.getStartsAt() : request.startsAt();
        BetEventStatus nextStatus = request.status() == null ? event.getStatus() : request.status();

        if (nextStatus == BetEventStatus.SETTLED || nextStatus == BetEventStatus.CANCELLED) {
            throw new ValidationException(
                    "Use the settle or cancel endpoint to finalize a betting event."
            );
        }
        if (nextStatus == BetEventStatus.OPEN && !nextStartsAt.isAfter(Instant.now(clock))) {
            throw new ValidationException("An OPEN event must have a startsAt value in the future.");
        }
        event.setName(nextName);
        event.setDescription(nextDescription);
        event.setStartsAt(nextStartsAt);
        event.setStatus(nextStatus);
        BetEvent savedEvent = betEventRepository.save(event);

        BetEventResponse response = buildEventResponse(savedEvent);
        publishEventUpdated(response);
        return response;
    }

    @Transactional
    public BetSelectionResponse updateSelectionOdds(
            UUID projectId,
            UUID eventId,
            UUID selectionId,
            UpdateSelectionOddsRequest request
    ) {
        BetEvent event = lockEvent(projectId, eventId);
        if (event.getStatus() != BetEventStatus.OPEN) {
            throw new ConflictException("Odds can only be updated while the event is OPEN.");
        }
        if (!event.getStartsAt().isAfter(Instant.now(clock))) {
            throw new ConflictException("Odds cannot be updated after the event has started.");
        }
        BetSelection selection = betSelectionRepository.findByIdForUpdate(selectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Selection not found: " + selectionId));
        BetMarket market = betMarketRepository.findById(selection.getMarketId())
                .orElseThrow(() -> new ResourceNotFoundException("Market not found for selection: " + selectionId));
        if (!market.getEventId().equals(event.getId())) {
            throw new ResourceNotFoundException("Selection does not belong to event: " + selectionId);
        }
        if (selection.getResult() != BetSelectionResult.PENDING) {
            throw new ConflictException("Cannot update odds for a selection that is already settled.");
        }
        selection.setOdds(normalizeOdds(request.odds()));
        BetSelection savedSelection = betSelectionRepository.save(selection);

        publishEventUpdated(buildEventResponse(event));
        return toSelectionResponse(savedSelection);
    }

    @Transactional
    public PlaceBetResponse placeBet(UUID projectId, PlaceBetRequest request, String rawIdempotencyKey) {
        if (request.eventId() == null || request.selectionId() == null) {
            throw new ValidationException("eventId and selectionId are required.");
        }
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);
        BigDecimal stake = normalizeStake(request.stakeUnits());
        String externalId = requireText(request.externalId(), "externalId");

        Customer customer = customerRepository.findByProjectIdAndExternalIdForUpdate(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));

        Optional<Bet> existingBet = betRepository.findByProjectIdAndIdempotencyKey(projectId, idempotencyKey);
        if (existingBet.isPresent()) {
            Bet bet = existingBet.get();
            validateBetReplay(bet, customer, request, stake);
            WalletBalanceResponse wallet = walletService.getBalance(projectId, customer.getId());
            return new PlaceBetResponse(BetResponse.from(bet), wallet, true);
        }

        BetEvent event = lockEvent(projectId, request.eventId());
        Instant now = Instant.now(clock);
        if (event.getStatus() != BetEventStatus.OPEN) {
            throw BettingOperationException.conflict("Event is not open for betting.");
        }
        if (!event.getStartsAt().isAfter(now)) {
            throw BettingOperationException.conflict("Event has already started and is closed for betting.");
        }

        BetSelection selection = betSelectionRepository.findById(request.selectionId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Selection not found: " + request.selectionId()
                ));
        BetMarket market = betMarketRepository.findById(selection.getMarketId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Market not found for selection: " + request.selectionId()
                ));
        if (!market.getEventId().equals(event.getId())) {
            throw new ResourceNotFoundException(
                    "Selection " + request.selectionId() + " does not belong to event " + request.eventId()
            );
        }
        if (!selection.isActive() || selection.getResult() != BetSelectionResult.PENDING) {
            throw BettingOperationException.conflict("Selection is not available for betting.");
        }

        Betting betting = effectiveBetting();
        long activeBets = betRepository.countByProjectIdAndCustomerIdAndStatus(
                projectId,
                customer.getId(),
                BetStatus.OPEN
        );
        if (activeBets >= betting.maxActiveBetsPerCustomer()) {
            throw BettingOperationException.conflict(
                    "Customer has reached the maximum of " + betting.maxActiveBetsPerCustomer()
                            + " active bets."
            );
        }

        BigDecimal odds = selection.getOdds();
        BigDecimal potentialPayout = MoneyUtils.scale(stake.multiply(odds));
        if (potentialPayout.compareTo(BigDecimal.ZERO) <= 0) {
            throw BettingOperationException.badRequest("Potential payout must be greater than zero.");
        }
        if (potentialPayout.compareTo(betting.maxPayoutUnits()) > 0) {
            throw BettingOperationException.badRequest(
                    "Potential payout " + MoneyUtils.format(potentialPayout)
                            + " exceeds the maximum allowed payout " + MoneyUtils.format(betting.maxPayoutUnits()) + "."
            );
        }

        Bet bet = new Bet();
        bet.setProjectId(projectId);
        bet.setCustomerId(customer.getId());
        bet.setEventId(event.getId());
        bet.setEventName(event.getName());
        bet.setMarketId(market.getId());
        bet.setMarketName(market.getName());
        bet.setSelectionId(selection.getId());
        bet.setSelectionName(selection.getName());
        bet.setStakeUnits(stake);
        bet.setOdds(odds);
        bet.setPotentialPayout(potentialPayout);
        bet.setStatus(BetStatus.OPEN);
        bet.setIdempotencyKey(idempotencyKey);
        bet.setPlacedAt(now);
        Bet savedBet = betRepository.save(bet);

        ObjectNode holdMetadata = JsonNodeFactory.instance.objectNode();
        holdMetadata.put("eventId", event.getId().toString());
        holdMetadata.put("marketId", market.getId().toString());
        holdMetadata.put("selectionId", selection.getId().toString());
        WalletMutationResponse hold = walletService.hold(
                projectId,
                customer.getId(),
                stake,
                WalletTransactionType.BET_STAKE_HOLD,
                "bet:" + savedBet.getId() + ":hold",
                "BET",
                savedBet.getId(),
                "Stake hold for bet " + savedBet.getId(),
                holdMetadata
        );
        savedBet.setHoldLedgerEntryId(hold.ledgerEntryId());
        savedBet = betRepository.save(savedBet);

        WalletBalanceResponse wallet = walletService.getBalance(projectId, customer.getId());
        enqueueBetPlaced(projectId, customer, savedBet);
        realtimePublisher.publish(
                "/topic/betting/events/" + event.getId() + "/bets",
                new BetPlacedRealtime(
                        savedBet.getId(),
                        event.getId(),
                        market.getId(),
                        selection.getId(),
                        savedBet.getStakeUnits(),
                        savedBet.getOdds(),
                        savedBet.getPotentialPayout(),
                        savedBet.getPlacedAt()
                )
        );
        return new PlaceBetResponse(BetResponse.from(savedBet), wallet, false);
    }

    @Transactional(readOnly = true)
    public BetResponse getBet(UUID projectId, UUID betId) {
        Bet bet = betRepository.findByProjectIdAndId(projectId, betId)
                .orElseThrow(() -> new ResourceNotFoundException("Bet not found: " + betId));
        return BetResponse.from(bet);
    }

    @Transactional(readOnly = true)
    public PageResponse<BetResponse> listCustomerBets(
            UUID projectId,
            String externalId,
            int offset,
            int limit
    ) {
        Customer customer = customerRepository.findByProjectIdAndExternalId(projectId, externalId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + externalId));
        Page<Bet> page = betRepository.findAllByProjectIdAndCustomerId(
                projectId,
                customer.getId(),
                OffsetPageRequest.of(offset, limit, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return PageResponse.of(
                page.getContent().stream().map(BetResponse::from).toList(),
                page.getTotalElements(),
                limit,
                offset
        );
    }

    @Transactional
    public SettleBetEventResponse settleEvent(
            UUID projectId,
            UUID eventId,
            SettleBetEventRequest request
    ) {
        if (request.results() == null || request.results().isEmpty()) {
            throw new ValidationException("Settlement results are required.");
        }
        BetEvent event = lockEvent(projectId, eventId);
        if (isTerminal(event.getStatus())) {
            throw new ConflictException("Betting event is already settled or canceled.");
        }

        List<BetMarket> markets = betMarketRepository.findAllByEventIdOrderBySortOrderAscIdAsc(eventId);
        List<UUID> marketIds = markets.stream().map(BetMarket::getId).toList();
        List<BetSelection> selections = marketIds.isEmpty()
                ? List.of()
                : betSelectionRepository.findAllByMarketIdInOrderByMarketIdAscIdAsc(marketIds);
        Map<UUID, BetSelection> selectionsById = new LinkedHashMap<>();
        Map<UUID, String> marketNameById = new HashMap<>();
        for (BetMarket market : markets) {
            marketNameById.put(market.getId(), market.getName());
        }
        for (BetSelection selection : selections) {
            selectionsById.put(selection.getId(), selection);
        }
        for (UUID resultSelectionId : request.results().keySet()) {
            if (!selectionsById.containsKey(resultSelectionId)) {
                throw new ValidationException(
                        "Selection " + resultSelectionId + " does not belong to event " + eventId + "."
                );
            }
        }

        Map<UUID, Integer> winsByMarket = new HashMap<>();
        Map<UUID, BetSelectionResult> results = new LinkedHashMap<>();
        for (BetSelection selection : selections) {
            BetSelectionResult result = request.results().get(selection.getId());
            if (result == null || result == BetSelectionResult.PENDING) {
                throw new ValidationException(
                        "A final result (WON, LOST or VOID) is required for selection "
                                + selection.getId() + "."
                );
            }
            results.put(selection.getId(), result);
            if (result == BetSelectionResult.WON) {
                int wins = winsByMarket.merge(selection.getMarketId(), 1, Integer::sum);
                if (wins > 1) {
                    throw new ValidationException(
                            "Market '" + marketNameById.getOrDefault(selection.getMarketId(), selection.getMarketId().toString())
                                    + "' cannot have more than one winning selection."
                    );
                }
            }
        }

        Instant now = Instant.now(clock);
        event.setStatus(BetEventStatus.SETTLED);
        event.setSettledAt(now);
        betEventRepository.save(event);

        for (BetSelection selection : selections) {
            selection.setResult(results.get(selection.getId()));
        }
        if (!selections.isEmpty()) {
            betSelectionRepository.saveAll(selections);
        }

        List<Bet> openBets = betRepository.findAllByProjectIdAndEventIdAndStatusOrderByCreatedAtAsc(
                projectId,
                eventId,
                BetStatus.OPEN
        );
        int batchSize = Math.max(1, effectiveBetting().settlementBatchSize());
        int wonBets = 0;
        int lostBets = 0;
        int voidBets = 0;
        BigDecimal totalPayout = MoneyUtils.zero();
        for (int start = 0; start < openBets.size(); start += batchSize) {
            int end = Math.min(start + batchSize, openBets.size());
            List<Bet> batch = openBets.subList(start, end);
            for (Bet bet : batch) {
                BetSelectionResult result = results.get(bet.getSelectionId());
                if (result == null) {
                    throw new ValidationException(
                            "No settlement result found for bet selection " + bet.getSelectionId() + "."
                    );
                }
                settleBet(projectId, bet, result, now);
                switch (result) {
                    case WON -> {
                        wonBets++;
                        totalPayout = totalPayout.add(bet.getPotentialPayout());
                    }
                    case LOST -> lostBets++;
                    case VOID -> voidBets++;
                    case PENDING -> throw new IllegalStateException("PENDING result reached settlement.");
                }
            }
            betRepository.saveAll(batch);
            betRepository.flush();
        }

        BigDecimal finalTotalPayout = MoneyUtils.scale(totalPayout);
        enqueueEventSettled(projectId, event, openBets.size(), wonBets, lostBets, voidBets, finalTotalPayout);
        BetEventResponse response = buildEventResponse(event);
        publishEventUpdated(response);
        return new SettleBetEventResponse(
                event.getId(),
                event.getStatus(),
                openBets.size(),
                wonBets,
                lostBets,
                voidBets,
                finalTotalPayout,
                event.getSettledAt(),
                response
        );
    }

    @Transactional
    public BetEventResponse cancelEvent(UUID projectId, UUID eventId) {
        BetEvent event = lockEvent(projectId, eventId);
        if (isTerminal(event.getStatus())) {
            throw new ConflictException("Betting event is already settled or canceled.");
        }
        Instant now = Instant.now(clock);
        event.setStatus(BetEventStatus.CANCELLED);
        event.setCanceledAt(now);
        betEventRepository.save(event);

        List<BetMarket> markets = betMarketRepository.findAllByEventIdOrderBySortOrderAscIdAsc(eventId);
        List<UUID> marketIds = markets.stream().map(BetMarket::getId).toList();
        List<BetSelection> selections = marketIds.isEmpty()
                ? List.of()
                : betSelectionRepository.findAllByMarketIdInOrderByMarketIdAscIdAsc(marketIds);
        for (BetSelection selection : selections) {
            selection.setResult(BetSelectionResult.VOID);
        }
        if (!selections.isEmpty()) {
            betSelectionRepository.saveAll(selections);
        }

        List<Bet> openBets = betRepository.findAllByProjectIdAndEventIdAndStatusOrderByCreatedAtAsc(
                projectId,
                eventId,
                BetStatus.OPEN
        );
        BigDecimal totalReleased = MoneyUtils.zero();
        for (Bet bet : openBets) {
            ObjectNode metadata = settlementMetadata(bet, "VOID");
            WalletMutationResponse release = walletService.releaseHold(
                    projectId,
                    bet.getCustomerId(),
                    bet.getStakeUnits(),
                    WalletTransactionType.BET_SETTLEMENT_VOID,
                    "bet:" + bet.getId() + ":settle",
                    "BET",
                    bet.getId(),
                    "Bet voided because event was canceled",
                    metadata
            );
            bet.setStatus(BetStatus.VOID);
            bet.setSettledAt(now);
            bet.setSettlementLedgerEntryId(release.ledgerEntryId());
            totalReleased = totalReleased.add(bet.getStakeUnits());
        }
        if (!openBets.isEmpty()) {
            betRepository.saveAll(openBets);
            betRepository.flush();
        }

        enqueueEventVoided(projectId, event, openBets.size(), MoneyUtils.scale(totalReleased));
        BetEventResponse response = buildEventResponse(event);
        publishEventUpdated(response);
        return response;
    }

    @Transactional
    public int closeDueEvents() {
        Instant now = Instant.now(clock);
        Page<BetEvent> duePage = betEventRepository.findAllByStatusAndStartsAtLessThanEqualOrderByStartsAtAsc(
                BetEventStatus.OPEN,
                now,
                OffsetPageRequest.of(0, 100)
        );
        int closedCount = 0;
        for (BetEvent candidate : duePage.getContent()) {
            Optional<BetEvent> locked = betEventRepository.findForUpdate(candidate.getId(), candidate.getProjectId());
            if (locked.isEmpty()) {
                continue;
            }
            BetEvent event = locked.get();
            if (event.getStatus() != BetEventStatus.OPEN || event.getStartsAt().isAfter(now)) {
                continue;
            }
            event.setStatus(BetEventStatus.CLOSED);
            BetEvent savedEvent = betEventRepository.save(event);
            publishEventUpdated(buildEventResponse(savedEvent));
            closedCount++;
        }
        return closedCount;
    }

    private void settleBet(UUID projectId, Bet bet, BetSelectionResult result, Instant now) {
        String description = resolveSettlementDescription(result);
        ObjectNode metadata = settlementMetadata(bet, result.name());
        String settlementKey = "bet:" + bet.getId() + ":settle";
        WalletMutationResponse ledger = applySettlement(
                projectId,
                bet,
                result,
                settlementKey,
                description,
                metadata
        );
        bet.setSettlementLedgerEntryId(ledger.ledgerEntryId());
        bet.setSettledAt(now);
    }

    private String resolveSettlementDescription(BetSelectionResult result) {
        String description;
        switch (result) {
            case WON:
                description = "Bet won settlement";
                break;
            case LOST:
                description = "Bet lost settlement";
                break;
            case VOID:
                description = "Bet voided settlement";
                break;
            case PENDING:
                throw new IllegalStateException("PENDING result cannot be settled.");
            default:
                throw new IllegalStateException("Unsupported settlement result: " + result);
        }
        return description;
    }

    private WalletMutationResponse applySettlement(
            UUID projectId,
            Bet bet,
            BetSelectionResult result,
            String settlementKey,
            String description,
            ObjectNode metadata
    ) {
        WalletMutationResponse ledger;
        switch (result) {
            case WON:
                bet.setStatus(BetStatus.WON);
                ledger = walletService.settleHold(
                        projectId,
                        bet.getCustomerId(),
                        bet.getStakeUnits(),
                        bet.getPotentialPayout(),
                        WalletTransactionType.BET_SETTLEMENT_WIN,
                        settlementKey,
                        "BET",
                        bet.getId(),
                        description,
                        metadata
                );
                break;
            case LOST:
                bet.setStatus(BetStatus.LOST);
                ledger = walletService.settleHold(
                        projectId,
                        bet.getCustomerId(),
                        bet.getStakeUnits(),
                        BigDecimal.ZERO,
                        WalletTransactionType.BET_SETTLEMENT_LOSS,
                        settlementKey,
                        "BET",
                        bet.getId(),
                        description,
                        metadata
                );
                break;
            case VOID:
                bet.setStatus(BetStatus.VOID);
                ledger = walletService.releaseHold(
                        projectId,
                        bet.getCustomerId(),
                        bet.getStakeUnits(),
                        WalletTransactionType.BET_SETTLEMENT_VOID,
                        settlementKey,
                        "BET",
                        bet.getId(),
                        description,
                        metadata
                );
                break;
            case PENDING:
                throw new IllegalStateException("PENDING result cannot be settled.");
            default:
                throw new IllegalStateException("Unsupported settlement result: " + result);
        }
        return ledger;
    }

    private ObjectNode settlementMetadata(Bet bet, String result) {
        ObjectNode metadata = JsonNodeFactory.instance.objectNode();
        metadata.put("eventId", bet.getEventId().toString());
        metadata.put("marketId", bet.getMarketId().toString());
        metadata.put("selectionId", bet.getSelectionId().toString());
        metadata.put("result", result);
        metadata.set("stakeUnits", JsonNodeFactory.instance.numberNode(bet.getStakeUnits()));
        return metadata;
    }

    private void enqueueBetPlaced(UUID projectId, Customer customer, Bet bet) {
        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("betId", bet.getId().toString());
        payload.put("customerId", customer.getId().toString());
        payload.put("externalId", customer.getExternalId());
        payload.put("eventId", bet.getEventId().toString());
        payload.put("marketId", bet.getMarketId().toString());
        payload.put("selectionId", bet.getSelectionId().toString());
        payload.set("stakeUnits", JsonNodeFactory.instance.numberNode(bet.getStakeUnits()));
        payload.set("odds", JsonNodeFactory.instance.numberNode(bet.getOdds()));
        payload.set("potentialPayout", JsonNodeFactory.instance.numberNode(bet.getPotentialPayout()));
        payload.put("status", bet.getStatus().name());
        payload.put("placedAt", bet.getPlacedAt().toString());
        webhookService.enqueue(projectId, WebhookEventType.BET_PLACED, payload);
    }

    private void enqueueEventSettled(
            UUID projectId,
            BetEvent event,
            int totalBets,
            int wonBets,
            int lostBets,
            int voidBets,
            BigDecimal totalPayout
    ) {
        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("eventId", event.getId().toString());
        payload.put("eventName", event.getName());
        payload.put("status", event.getStatus().name());
        payload.put("totalBets", totalBets);
        payload.put("wonBets", wonBets);
        payload.put("lostBets", lostBets);
        payload.put("voidBets", voidBets);
        payload.set("totalPayout", JsonNodeFactory.instance.numberNode(totalPayout));
        payload.put("settledAt", event.getSettledAt().toString());
        webhookService.enqueue(projectId, WebhookEventType.BET_SETTLED, payload);
    }

    private void enqueueEventVoided(UUID projectId, BetEvent event, int voidedBets, BigDecimal totalReleased) {
        ObjectNode payload = JsonNodeFactory.instance.objectNode();
        payload.put("eventId", event.getId().toString());
        payload.put("eventName", event.getName());
        payload.put("status", event.getStatus().name());
        payload.put("voidedBets", voidedBets);
        payload.set("totalReleasedUnits", JsonNodeFactory.instance.numberNode(totalReleased));
        payload.put("canceledAt", event.getCanceledAt().toString());
        webhookService.enqueue(projectId, WebhookEventType.BET_VOIDED, payload);
    }

    private void publishEventUpdated(BetEventResponse response) {
        realtimePublisher.publish("/topic/betting/events/" + response.id(), response);
        realtimePublisher.publish("/topic/betting/events", response);
    }

    private BetEventResponse buildEventResponse(BetEvent event) {
        List<BetMarket> markets = betMarketRepository.findAllByEventIdOrderBySortOrderAscIdAsc(event.getId());
        Map<UUID, List<BetSelection>> selectionsByMarket = new HashMap<>();
        if (!markets.isEmpty()) {
            List<UUID> marketIds = markets.stream().map(BetMarket::getId).toList();
            List<BetSelection> selections = betSelectionRepository
                    .findAllByMarketIdInOrderByMarketIdAscIdAsc(marketIds);
            for (BetSelection selection : selections) {
                selectionsByMarket.computeIfAbsent(selection.getMarketId(), ignored -> new ArrayList<>())
                        .add(selection);
            }
        }
        List<BetMarketResponse> marketResponses = markets.stream()
                .map(market -> new BetMarketResponse(
                        market.getId(),
                        market.getEventId(),
                        market.getName(),
                        market.getSortOrder(),
                        selectionsByMarket.getOrDefault(market.getId(), List.of())
                                .stream()
                                .map(this::toSelectionResponse)
                                .toList()
                ))
                .toList();
        return new BetEventResponse(
                event.getId(),
                event.getProjectId(),
                event.getName(),
                event.getDescription(),
                event.getStartsAt(),
                event.getStatus(),
                event.getSettledAt(),
                event.getCanceledAt(),
                marketResponses,
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }

    private BetSelectionResponse toSelectionResponse(BetSelection selection) {
        return new BetSelectionResponse(
                selection.getId(),
                selection.getMarketId(),
                selection.getName(),
                selection.getOdds(),
                selection.getResult(),
                selection.isActive()
        );
    }

    private void validateBetReplay(Bet bet, Customer customer, PlaceBetRequest request, BigDecimal stake) {
        boolean same = bet.getCustomerId().equals(customer.getId())
                && bet.getEventId().equals(request.eventId())
                && bet.getSelectionId().equals(request.selectionId())
                && bet.getStakeUnits().compareTo(stake) == 0;
        if (!same) {
            throw new ConflictException("Idempotency-Key was already used with different bet parameters.");
        }
    }

    private BetEvent requireEvent(UUID projectId, UUID eventId) {
        return betEventRepository.findByIdAndProjectId(eventId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Betting event not found: " + eventId));
    }

    private BetEvent lockEvent(UUID projectId, UUID eventId) {
        return betEventRepository.findForUpdate(eventId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Betting event not found: " + eventId));
    }

    private boolean isTerminal(BetEventStatus status) {
        return status == BetEventStatus.SETTLED || status == BetEventStatus.CANCELLED;
    }

    private BigDecimal normalizeStake(BigDecimal rawStake) {
        if (rawStake == null) {
            throw new ValidationException("stakeUnits is required.");
        }
        BigDecimal stake = MoneyUtils.scale(rawStake);
        if (stake.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("stakeUnits must be greater than zero.");
        }
        Betting betting = effectiveBetting();
        if (stake.compareTo(betting.minStakeUnits()) < 0) {
            throw BettingOperationException.badRequest(
                    "Stake must be at least " + MoneyUtils.format(betting.minStakeUnits()) + " units."
            );
        }
        if (stake.compareTo(betting.maxStakeUnits()) > 0) {
            throw BettingOperationException.badRequest(
                    "Stake must not exceed " + MoneyUtils.format(betting.maxStakeUnits()) + " units."
            );
        }
        return stake;
    }

    private BigDecimal normalizeOdds(BigDecimal rawOdds) {
        if (rawOdds == null) {
            throw new ValidationException("odds is required.");
        }
        BigDecimal odds = rawOdds.setScale(4, RoundingMode.HALF_UP);
        if (odds.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Odds must be greater than zero.");
        }
        Betting betting = effectiveBetting();
        if (odds.compareTo(betting.minOdds()) < 0) {
            throw new ValidationException("Odds must be at least " + betting.minOdds() + ".");
        }
        if (odds.compareTo(betting.maxOdds()) > 0) {
            throw new ValidationException("Odds must not exceed " + betting.maxOdds() + ".");
        }
        return odds;
    }

    private String normalizeIdempotencyKey(String rawIdempotencyKey) {
        if (!StringUtils.hasText(rawIdempotencyKey)) {
            return "auto:" + UUID.randomUUID();
        }
        String key = rawIdempotencyKey.trim();
        if (key.length() > 160) {
            throw new ValidationException("Idempotency-Key must not exceed 160 characters.");
        }
        return key;
    }

    private Betting effectiveBetting() {
        Betting configured = appProperties.betting();
        return configured == null ? DEFAULT_BETTING : configured;
    }

    private String requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(field + " must not be blank.");
        }
        return value.trim();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
