package com.subos.lottery.usage.usecase;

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
import com.subos.lottery.billablemetric.enums.ChargeModel;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculator;
import com.subos.lottery.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.lottery.billablemetric.service.charge.VolumeBasedChargeCalculator;
import com.subos.lottery.common.exception.QuotaExceededException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.customer.repository.CustomerRepository;
import com.subos.lottery.entity.BillableMetric;
import com.subos.lottery.entity.Charge;
import com.subos.lottery.entity.Customer;
import com.subos.lottery.entity.Membership;
import com.subos.lottery.entity.Plan;
import com.subos.lottery.entity.UsageEvent;
import com.subos.lottery.membership.repository.MembershipRepository;
import com.subos.lottery.membership.service.MembershipService;
import com.subos.lottery.membership.service.MembershipService.ActiveMetricContext;
import com.subos.lottery.usage.dto.UsageDtos.AddUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.CreateUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.ResetUsageEventRequest;
import com.subos.lottery.usage.dto.UsageDtos.UsageCheckResponse;
import com.subos.lottery.usage.dto.UsageDtos.UsageEventResponse;
import com.subos.lottery.usage.enums.UsageOperation;
import com.subos.lottery.usage.repository.UsageEventRepository;
import com.subos.lottery.webhook.service.WebhookService;

class UsageUseCasesTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T12:00:00Z");
    private static final String CUSTOMER_EXTERNAL_ID = "customer-1";
    private static final String METRIC_CODE = "tokens";

    private UsageEventRepository usageEventRepository;
    private CustomerRepository customerRepository;
    private MembershipRepository membershipRepository;
    private MembershipService membershipService;
    private ChargeCalculatorRegistry calculatorRegistry;
    private WebhookService webhookService;
    private CreateUsageEvent createUsageEvent;
    private AddCreditUnit addCreditUnit;
    private ResetUsageEvent resetUsageEvent;
    private CheckUserUsageEvent checkUserUsageEvent;

    private UUID projectId;
    private UUID customerId;
    private UUID membershipId;
    private UUID metricId;
    private Customer customer;
    private Membership membership;
    private Charge charge;
    private ObjectNode metaNode;
    private ObjectNode usageNode;

    @BeforeEach
    void setUp() {
        usageEventRepository = mock(UsageEventRepository.class);
        customerRepository = mock(CustomerRepository.class);
        membershipRepository = mock(MembershipRepository.class);
        membershipService = mock(MembershipService.class);
        calculatorRegistry = mock(ChargeCalculatorRegistry.class);
        webhookService = mock(WebhookService.class);
        createUsageEvent = new CreateUsageEvent(
                usageEventRepository,
                customerRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry,
                webhookService
        );
        addCreditUnit = new AddCreditUnit(
                usageEventRepository,
                customerRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry
        );
        resetUsageEvent = new ResetUsageEvent(
                usageEventRepository,
                customerRepository,
                membershipRepository,
                membershipService,
                calculatorRegistry,
                webhookService
        );
        checkUserUsageEvent = new CheckUserUsageEvent(customerRepository, membershipService);

        projectId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        membershipId = UUID.randomUUID();
        metricId = UUID.randomUUID();

        customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);
        when(customer.getExternalId()).thenReturn(CUSTOMER_EXTERNAL_ID);
        when(customerRepository.getByProjectIdAndExternalId(projectId, CUSTOMER_EXTERNAL_ID))
                .thenReturn(customer);

        metaNode = JsonNodeFactory.instance.objectNode();
        usageNode = JsonNodeFactory.instance.objectNode();

        membership = mock(Membership.class);
        when(membership.getId()).thenReturn(membershipId);
        when(membership.getMeta()).thenReturn(metaNode);
        when(membership.getUsage()).thenReturn(usageNode);
        when(membershipRepository.findActiveForUpdate(projectId, customerId))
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
        when(membershipService.requireActiveMetricContext(projectId, customerId, METRIC_CODE))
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
                        CUSTOMER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("30"),
                        null
                )
        );

        assertEquals(UsageOperation.CONSUME, response.operation());
        assertEquals(new BigDecimal("30.00"), response.units());
        assertEquals(new BigDecimal("40.00"), response.unitsUsed());
        assertEquals(new BigDecimal("60.00"), response.availableUnits());
    }

    @Test
    void consumeFixedUsageCanUseGraceUnits() {
        configureFixedUsage("100", "100");

        UsageEventResponse response = createUsageEvent.execute(
                projectId,
                new CreateUsageEventRequest(
                        CUSTOMER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("5"),
                        null
                )
        );

        assertEquals(new BigDecimal("105.00"), response.unitsUsed());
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
                                CUSTOMER_EXTERNAL_ID,
                                METRIC_CODE,
                                TIMESTAMP,
                                new BigDecimal("6"),
                                null
                        )
                )
        );
    }

    @Test
    void addFixedCreditsRestoresConsumedUnits() {
        configureFixedUsage("100", "30");

        UsageEventResponse response = addCreditUnit.execute(
                projectId,
                new AddUsageEventRequest(
                        CUSTOMER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("12.5"),
                        null
                )
        );

        assertEquals(UsageOperation.ADD, response.operation());
        assertEquals(new BigDecimal("17.50"), response.unitsUsed());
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
                                CUSTOMER_EXTERNAL_ID,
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
                        CUSTOMER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("50"),
                        null
                )
        );

        assertEquals(UsageOperation.RESET, response.operation());
        assertEquals(new BigDecimal("50.00"), response.unitsUsed());
        assertEquals(new BigDecimal("50.00"), response.availableUnits());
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
                        CUSTOMER_EXTERNAL_ID,
                        METRIC_CODE,
                        TIMESTAMP,
                        new BigDecimal("10"),
                        null
                )
        );

        assertEquals(UsageOperation.ADD, response.operation());
        assertEquals(new BigDecimal("15.00"), response.unitsUsed());
        assertNull(response.availableUnits());
        verify(membership).setCharge(new BigDecimal("27.50"));
    }

    @Test
    void checkFixedUsageIncludesGraceQuota() {
        configureFixedUsage("100", "105");

        UsageCheckResponse response = checkUserUsageEvent.execute(
                projectId,
                CUSTOMER_EXTERNAL_ID,
                METRIC_CODE,
                new BigDecimal("5")
        );

        assertEquals(true, response.available());
        assertEquals(new BigDecimal("105.00"), response.usedUnits());
        assertEquals(new BigDecimal("5.00"), response.availableUnits());
    }

    private void configureFixedUsage(String allocated, String used) {
        metaNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal(allocated)));
        usageNode.set(METRIC_CODE, JsonNodeFactory.instance.numberNode(new BigDecimal(used)));
    }
}
