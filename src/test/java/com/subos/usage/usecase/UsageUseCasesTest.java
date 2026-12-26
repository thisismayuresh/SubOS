package com.subos.usage.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.billablemetric.service.charge.ChargeCalculator;
import com.subos.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.billablemetric.service.charge.VolumeBasedChargeCalculator;
import com.subos.common.exception.QuotaExceededException;
import com.subos.common.exception.ValidationException;
import com.subos.user.repository.UserRepository;
import com.subos.entity.BillableMetric;
import com.subos.entity.Charge;
import com.subos.entity.User;
import com.subos.entity.Membership;
import com.subos.entity.Plan;
import com.subos.entity.UsageEvent;
import com.subos.membership.repository.MembershipRepository;
import com.subos.membership.service.MembershipService;
import com.subos.membership.service.MembershipService.ActiveMetricContext;
import com.subos.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.usage.enums.UsageOperation;
import com.subos.usage.repository.UsageEventRepository;
import com.subos.webhook.service.WebhookService;

class UsageUseCasesTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T12:00:00Z");
    private static final String USER_EXTERNAL_ID = "user-1";
    private static final String METRIC_CODE = "TOKENS";

    private UsageEventRepository usageEventRepository;
    private UserRepository userRepository;
    private MembershipRepository membershipRepository;
    private MembershipService membershipService;
    private ChargeCalculatorRegistry calculatorRegistry;
    private WebhookService webhookService;
    private CreateUsageEvent createUsageEvent;
    private AddCreditUnit addCreditUnit;
    private ResetUsageEvent resetUsageEvent;
    private CheckUserUsageEvent checkUserUsageEvent;

    private UUID projectId;
    private UUID userId;
    private UUID membershipId;
    private UUID metricId;
    private User user;
    private Membership membership;
    private Charge charge;
    private ObjectNode metaNode;
    private ObjectNode usageNode;

    @BeforeEach
    void setUp() {
        usageEventRepository = mock(UsageEventRepository.class);
        userRepository = mock(UserRepository.class);
        membershipRepository = mock(MembershipRepository.class);
        membershipService = mock(MembershipService.class);
        calculatorRegistry = mock(ChargeCalculatorRegistry.class);
        webhookService = mock(WebhookService.class);
        createUsageEvent = new CreateUsageEvent(
                usageEventRepository,
                userRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry,
                webhookService
        );
        addCreditUnit = new AddCreditUnit(
                usageEventRepository,
                userRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry
        );
        resetUsageEvent = new ResetUsageEvent(
                usageEventRepository,
                userRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry,
                webhookService
        );
        checkUserUsageEvent = new CheckUserUsageEvent(userRepository, membershipService, calculatorRegistry);

        projectId = UUID.randomUUID();
        userId = UUID.randomUUID();
        membershipId = UUID.randomUUID();
        metricId = UUID.randomUUID();

        user = mock(User.class);
        when(user.getId()).thenReturn(userId);
        when(user.getExternalId()).thenReturn(USER_EXTERNAL_ID);
        when(userRepository.getByProjectIdAndExternalId(projectId, USER_EXTERNAL_ID))
                .thenReturn(user);

        metaNode = JsonNodeFactory.instance.objectNode();
        usageNode = JsonNodeFactory.instance.objectNode();

        membership = mock(Membership.class);
        when(membership.getId()).thenReturn(membershipId);
        when(membership.getMeta()).thenReturn(metaNode);
        when(membership.getUsage()).thenReturn(usageNode);
        when(membershipRepository.findActiveForUpdate(projectId, userId))
                .thenReturn(List.of(membership));
        when(membershipRepository.save(any(Membership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BillableMetric metric = mock(BillableMetric.class);
        when(metric.getCode()).thenReturn(METRIC_CODE);
        when(metric.getId()).thenReturn(metricId);

        charge = mock(Charge.class);
        when(charge.getChargeModel()).thenReturn(ChargeModel.FIXED);
        when(charge.getGracePercentage()).thenReturn(BigDecimal.TEN);
        when(charge.getBillableMetric()).thenReturn(metric);

        Plan plan = mock(Plan.class);
        ActiveMetricContext context = new ActiveMetricContext(membership, plan, charge, metric);
        when(membershipService.requireActiveMetricContext(projectId, userId, METRIC_CODE))
                .thenReturn(context);
        when(usageEventRepository.save(any(UsageEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void consumeFixedUsageAddsToUsedAndReturnsAvailableUnits() {
        configureFixedUsage("100", "10");

        UsageEventResponse response = createUsageEvent.execute(
                projectId,
                new CreateUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("30"),
                        null
                )
        );

        assertEquals(UsageOperation.CONSUME, response.operation());
        assertEquals(new BigDecimal("30.00"), response.units());
        assertEquals(new BigDecimal("40.00"), response.unitsUsed());
        assertEquals(new BigDecimal("30.00"), response.consumedUnits());
        assertEquals(new BigDecimal("60.00"), response.availableUnits());
    }

    @Test
    void consumeFixedUsageCanUseGraceUnits() {
        configureFixedUsage("100", "100");

        UsageEventResponse response = createUsageEvent.execute(
                projectId,
                new CreateUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("5"),
                        null
                )
        );

        assertEquals(new BigDecimal("105.00"), response.unitsUsed());
        assertEquals(new BigDecimal("5.00"), response.consumedUnits());
        assertEquals(new BigDecimal("5.00"), response.availableUnits());
    }

    @Test
    void consumeFixedUsageRejectsAmountAboveRemainingGrace() {
        configureFixedUsage("100", "105");

        assertThrows(
                QuotaExceededException.class,
                () -> createUsageEvent.execute(
                        projectId,
                        new CreateUsageEventRequest(
                                USER_EXTERNAL_ID,
                                METRIC_CODE,
                                TIMESTAMP,
                                new BigDecimal("6"),
                                null
                        )
                )
        );
    }

    @Test
    void consumeUnlimitedFixedUsageHasNoQuotaCeiling() {
        metaNode.put(METRIC_CODE, "unlimited");
        usageNode.put(METRIC_CODE, new BigDecimal("1000000"));

        UsageEventResponse response = createUsageEvent.execute(
                projectId,
                new CreateUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("250000.5"),
                        null
                )
        );

        assertEquals(new BigDecimal("1250000.50"), response.unitsUsed());
        assertEquals(new BigDecimal("250000.50"), response.consumedUnits());
        assertEquals("unlimited", response.availableUnits());
    }

    @Test
    void checkUnlimitedFixedUsageAlwaysReportsAvailable() {
        metaNode.put(METRIC_CODE, "unlimited");
        usageNode.put(METRIC_CODE, new BigDecimal("500"));

        UsageCheckResponse response = checkUserUsageEvent.execute(
                projectId,
                USER_EXTERNAL_ID,
                METRIC_CODE,
                new BigDecimal("999999")
        );

        assertEquals(true, response.available());
        assertEquals("unlimited", response.availableUnits());
        assertEquals(new BigDecimal("500.00"), response.usedUnits());
    }

    @Test
    void addUnlimitedFixedCreditsRestoresConsumedUnits() {
        metaNode.put(METRIC_CODE, "unlimited");
        usageNode.put(METRIC_CODE, new BigDecimal("100"));

        UsageEventResponse response = addCreditUnit.execute(
                projectId,
                new AddUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("40"),
                        null
                )
        );

        assertEquals(new BigDecimal("60.00"), response.unitsUsed());
        assertEquals("unlimited", response.availableUnits());
    }

    @Test
    void resetUnlimitedFixedUsageAllowsAnyTotal() {
        metaNode.put(METRIC_CODE, "unlimited");
        usageNode.put(METRIC_CODE, new BigDecimal("100"));

        UsageEventResponse response = resetUsageEvent.execute(
                projectId,
                new ResetUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("999999"),
                        null
                )
        );

        assertEquals(new BigDecimal("999999.00"), response.unitsUsed());
        assertEquals("unlimited", response.availableUnits());
    }

    @Test
    void addFixedCreditsRestoresConsumedUnits() {
        configureFixedUsage("100", "30");

        UsageEventResponse response = addCreditUnit.execute(
                projectId,
                new AddUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("12.5"),
                        null
                )
        );

        assertEquals(UsageOperation.ADD, response.operation());
        assertEquals(new BigDecimal("17.50"), response.unitsUsed());
        assertEquals(new BigDecimal("0.00"), response.consumedUnits());
        assertEquals(new BigDecimal("82.50"), response.availableUnits());
    }

    @Test
    void addFixedCreditsRejectsAmountAboveUsedUnits() {
        configureFixedUsage("100", "10");

        assertThrows(
                ValidationException.class,
                () -> addCreditUnit.execute(
                        projectId,
                        new AddUsageEventRequest(
                                USER_EXTERNAL_ID,
                                METRIC_CODE,
                                TIMESTAMP,
                                new BigDecimal("20"),
                                null
                        )
                )
        );
    }

    @Test
    void resetFixedUsageReplacesUsedUnits() {
        configureFixedUsage("100", "30");

        UsageEventResponse response = resetUsageEvent.execute(
                projectId,
                new ResetUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("50"),
                        null
                )
        );

        assertEquals(UsageOperation.RESET, response.operation());
        assertEquals(new BigDecimal("50.00"), response.unitsUsed());
        assertEquals(new BigDecimal("20.00"), response.consumedUnits());
        assertEquals(new BigDecimal("50.00"), response.availableUnits());
    }

    @Test
    void resetFixedUsageToZeroRestoresFullAllocation() {
        configureFixedUsage("100", "30");

        UsageEventResponse response = resetUsageEvent.execute(
                projectId,
                new ResetUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        BigDecimal.ZERO,
                        null
                )
        );

        assertEquals(new BigDecimal("0.00"), response.unitsUsed());
        assertEquals(new BigDecimal("0.00"), response.consumedUnits());
        assertEquals(new BigDecimal("100.00"), response.availableUnits());
    }

    @Test
    void addVolumeCreditsReducesUsedUnitsAndRecalculatesCharge() {
        when(charge.getChargeModel()).thenReturn(ChargeModel.VOLUME_BASED);
        ArrayNode tiers = JsonNodeFactory.instance.arrayNode();
        ObjectNode firstTier = tiers.addObject();
        firstTier.put("firstUnit", 1);
        firstTier.put("lastUnit", 10);
        firstTier.put("perUnit", 2);
        ObjectNode secondTier = tiers.addObject();
        secondTier.put("firstUnit", 11);
        secondTier.putNull("lastUnit");
        secondTier.put("perUnit", 1.5);
        metaNode.set(METRIC_CODE, tiers);
        usageNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal("25")));
        ChargeCalculator calculator = new VolumeBasedChargeCalculator();
        when(calculatorRegistry.require(ChargeModel.VOLUME_BASED)).thenReturn(calculator);

        UsageEventResponse response = addCreditUnit.execute(
                projectId,
                new AddUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("10"),
                        null
                )
        );

        assertEquals(UsageOperation.ADD, response.operation());
        assertEquals(new BigDecimal("15.00"), response.unitsUsed());
        assertEquals(new BigDecimal("0.00"), response.consumedUnits());
        assertNull(response.availableUnits());
        assertEquals(new BigDecimal("27.500000"), response.charge());
        verify(membership).setCharge(new BigDecimal("27.500000"));
    }

    @Test
    void consumeVolumeUsageTriggersPaidTierAfterFreeUnitsAndReturnsCharge() {
        when(charge.getChargeModel()).thenReturn(ChargeModel.VOLUME_BASED);
        metaNode.set(METRIC_CODE, volumeTiers());
        usageNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal("10")));
        when(calculatorRegistry.require(ChargeModel.VOLUME_BASED))
                .thenReturn(new VolumeBasedChargeCalculator());

        UsageEventResponse response = createUsageEvent.execute(
                projectId,
                new CreateUsageEventRequest(
                        USER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        BigDecimal.ONE,
                        null
                )
        );

        assertEquals(new BigDecimal("11.00"), response.unitsUsed());
        assertEquals(new BigDecimal("1.00"), response.consumedUnits());
        assertNull(response.availableUnits());
        assertEquals(new BigDecimal("0.001000"), response.charge());
        verify(membership).setCharge(new BigDecimal("0.001000"));
    }

    @Test
    void checkVolumeUsageReturnsCurrentCharge() {
        when(charge.getChargeModel()).thenReturn(ChargeModel.VOLUME_BASED);
        metaNode.set(METRIC_CODE, volumeTiers());
        usageNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal("25")));
        when(calculatorRegistry.require(ChargeModel.VOLUME_BASED))
                .thenReturn(new VolumeBasedChargeCalculator());

        UsageCheckResponse response = checkUserUsageEvent.execute(
                projectId,
                USER_EXTERNAL_ID,
                METRIC_CODE,
                BigDecimal.ONE
        );

        assertEquals(true, response.available());
        assertEquals(new BigDecimal("25.00"), response.usedUnits());
        assertNull(response.availableUnits());
        assertEquals(new BigDecimal("0.015000"), response.charge());
    }

    @Test
    void checkFixedUsageIncludesGraceQuota() {
        configureFixedUsage("100", "105");

        UsageCheckResponse response = checkUserUsageEvent.execute(
                projectId,
                USER_EXTERNAL_ID,
                METRIC_CODE,
                new BigDecimal("5")
        );

        assertEquals(true, response.available());
        assertEquals(new BigDecimal("105.00"), response.usedUnits());
        assertEquals(new BigDecimal("5.00"), response.availableUnits());
    }

    private ArrayNode volumeTiers() {
        ArrayNode tiers = JsonNodeFactory.instance.arrayNode();
        ObjectNode freeTier = tiers.addObject();
        freeTier.put("firstUnit", 1);
        freeTier.put("lastUnit", 10);
        freeTier.put("perUnit", 0);
        ObjectNode paidTier = tiers.addObject();
        paidTier.put("firstUnit", 11);
        paidTier.put("lastUnit", 100);
        paidTier.put("perUnit", 0.001);
        ObjectNode upperPaidTier = tiers.addObject();
        upperPaidTier.put("firstUnit", 101);
        upperPaidTier.putNull("lastUnit");
        upperPaidTier.put("perUnit", 0.002);
        return tiers;
    }

    private void configureFixedUsage(String allocated, String used) {
        metaNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal(allocated)));
        usageNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal(used)));
    }
}
