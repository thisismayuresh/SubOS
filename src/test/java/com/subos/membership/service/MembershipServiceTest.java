package com.subos.membership.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.billablemetric.service.charge.ChargeCalculatorRegistry;
import com.subos.common.exception.ResourceNotFoundException;
import com.subos.entity.BillableMetric;
import com.subos.entity.Charge;
import com.subos.entity.Membership;
import com.subos.entity.Plan;
import com.subos.entity.User;
import com.subos.membership.dto.MembershipDtos.UserMetricsResponse;
import com.subos.membership.repository.MembershipRepository;
import com.subos.plans.repository.ChargeRepository;
import com.subos.plans.repository.PlanRepository;
import com.subos.user.repository.UserRepository;
import com.subos.webhook.service.WebhookService;

class MembershipServiceTest {

    private MembershipRepository membershipRepository;
    private PlanRepository planRepository;
    private ChargeRepository chargeRepository;
    private UserRepository userRepository;
    private MembershipService membershipService;

    private UUID projectId;
    private UUID userId;
    private UUID planId;
    private Membership membership;

    @BeforeEach
    void setUp() {
        membershipRepository = mock(MembershipRepository.class);
        planRepository = mock(PlanRepository.class);
        chargeRepository = mock(ChargeRepository.class);
        userRepository = mock(UserRepository.class);
        membershipService = new MembershipService(
                membershipRepository,
                planRepository,
                chargeRepository,
                userRepository,
                mock(ChargeCalculatorRegistry.class),
                mock(WebhookService.class),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        );

        projectId = UUID.randomUUID();
        userId = UUID.randomUUID();
        planId = UUID.randomUUID();

        membership = new Membership();
        membership.setProjectId(projectId);
        membership.setUserId(userId);
        membership.setPlanId(planId);
    }

    @Test
    void applyAddonMergesIntoActiveMembershipWithoutResettingUsage() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("CREDITS", 10);
        membership.setMeta(meta);
        ObjectNode usage = JsonNodeFactory.instance.objectNode();
        usage.put("CREDITS", 4);
        membership.setUsage(usage);

        Plan addonPlan = new Plan();
        addonPlan.setCode("credits-50");
        addonPlan.setName("50 Credits");
        addonPlan.addCharge(charge("CREDITS", ChargeModel.FIXED, "{\"units\":10}"));
        addonPlan.addCharge(charge("BONUS_CREDITS", ChargeModel.FIXED, "{\"units\":5}"));
        addonPlan.addCharge(charge("API_CALLS", ChargeModel.BINARY, "{\"available\":true}"));

        when(membershipRepository.findActiveForUpdate(projectId, userId))
                .thenReturn(List.of(membership));
        when(membershipRepository.save(any(Membership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Membership updated = membershipService.applyAddon(projectId, userId, addonPlan);

        assertEquals(20, updated.getMeta().get("CREDITS").decimalValue().intValue());
        assertEquals(5, updated.getMeta().get("BONUS_CREDITS").decimalValue().intValue());
        assertTrue(updated.getMeta().get("API_CALLS").booleanValue());
        assertEquals(4, updated.getUsage().get("CREDITS").decimalValue().intValue());
        assertEquals(0, updated.getUsage().get("BONUS_CREDITS").decimalValue().intValue());
    }

    @Test
    void applyAddonCanGrantUnlimitedMetric() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("CREDITS", 10);
        membership.setMeta(meta);
        ObjectNode usage = JsonNodeFactory.instance.objectNode();
        usage.put("CREDITS", 4);
        membership.setUsage(usage);

        Plan addonPlan = new Plan();
        addonPlan.setCode("unlimited-credits");
        addonPlan.setName("Unlimited Credits");
        addonPlan.addCharge(charge("CREDITS", ChargeModel.FIXED, "{\"units\":\"unlimited\"}"));

        when(membershipRepository.findActiveForUpdate(projectId, userId))
                .thenReturn(List.of(membership));
        when(membershipRepository.save(any(Membership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Membership updated = membershipService.applyAddon(projectId, userId, addonPlan);

        assertEquals("unlimited", updated.getMeta().get("CREDITS").asText());
        assertEquals(4, updated.getUsage().get("CREDITS").decimalValue().intValue());
    }

    @Test
    void applyFiniteAddonKeepsExistingUnlimitedMetric() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("CREDITS", "unlimited");
        membership.setMeta(meta);

        Plan addonPlan = new Plan();
        addonPlan.setCode("credits-50");
        addonPlan.setName("50 Credits");
        addonPlan.addCharge(charge("CREDITS", ChargeModel.FIXED, "{\"units\":50}"));

        when(membershipRepository.findActiveForUpdate(projectId, userId))
                .thenReturn(List.of(membership));
        when(membershipRepository.save(any(Membership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Membership updated = membershipService.applyAddon(projectId, userId, addonPlan);

        assertEquals("unlimited", updated.getMeta().get("CREDITS").asText());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUserMetricsReportsUnlimitedFixedMetric() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("UNLIMITED_CREDITS", "unlimited");
        membership.setMeta(meta);
        ObjectNode usage = JsonNodeFactory.instance.objectNode();
        usage.put("UNLIMITED_CREDITS", 150);
        membership.setUsage(usage);

        Plan plan = new Plan();
        plan.setCode("unlimited-monthly");
        plan.setName("Unlimited Monthly");
        plan.addCharge(charge("UNLIMITED_CREDITS", ChargeModel.FIXED, "{\"units\":\"unlimited\"}"));

        when(membershipRepository.findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, userId))
                .thenReturn(Optional.of(membership));
        when(planRepository.findDetailedByIdAndProjectId(planId, projectId))
                .thenReturn(Optional.of(plan));

        User user = mock(User.class);
        when(user.getId()).thenReturn(userId);
        when(user.getExternalId()).thenReturn("user-1");
        when(userRepository.getByProjectIdAndExternalId(projectId, "user-1")).thenReturn(user);

        UserMetricsResponse response = membershipService.getUserMetrics(projectId, "user-1");

        Map<String, Object> metric = (Map<String, Object>) response.meta().get("UNLIMITED_CREDITS");
        assertEquals("unlimited", metric.get("allocated"));
        assertEquals("unlimited", metric.get("available"));
        assertEquals("unlimited", metric.get("remaining"));
        assertEquals(0, new BigDecimal("150.00").compareTo((BigDecimal) metric.get("used")));
    }

    @Test
    void requireActiveMetricContextRejectsMetricMissingFromMembershipMeta() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("CREDITS", 10);
        membership.setMeta(meta);

        Plan plan = new Plan();
        plan.setCode("starter-monthly");
        plan.setName("Starter Monthly");
        when(membershipRepository.findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, userId))
                .thenReturn(Optional.of(membership));
        when(planRepository.findDetailedByIdAndProjectId(planId, projectId))
                .thenReturn(Optional.of(plan));

        assertThrows(
                ResourceNotFoundException.class,
                () -> membershipService.requireActiveMetricContext(projectId, userId, "BONUS_CREDITS")
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void getUserMetricsComputesAvailableFromMetaMinusUsageAndResolvesAddonCharge() {
        ObjectNode meta = JsonNodeFactory.instance.objectNode();
        meta.put("CREDITS", 10);
        meta.put("BONUS_CREDITS", 15);
        membership.setMeta(meta);
        ObjectNode usage = JsonNodeFactory.instance.objectNode();
        usage.put("CREDITS", 4);
        usage.put("BONUS_CREDITS", 5);
        membership.setUsage(usage);

        Plan plan = new Plan();
        plan.setCode("starter-monthly");
        plan.setName("Starter Monthly");
        Charge planCharge = charge("CREDITS", ChargeModel.FIXED, "{\"units\":10}");
        plan.addCharge(planCharge);
        Charge addonCharge = charge("BONUS_CREDITS", ChargeModel.FIXED, "{\"units\":10}");

        when(membershipRepository.findFirstByProjectIdAndUserIdAndActiveTrueOrderBySortOrderDesc(projectId, userId))
                .thenReturn(Optional.of(membership));
        when(planRepository.findDetailedByIdAndProjectId(planId, projectId))
                .thenReturn(Optional.of(plan));
        when(chargeRepository.findAllByProjectIdAndMetricCode(projectId, "BONUS_CREDITS"))
                .thenReturn(List.of(addonCharge));

        User user = mock(User.class);
        when(user.getId()).thenReturn(userId);
        when(user.getExternalId()).thenReturn("user-1");
        when(userRepository.getByProjectIdAndExternalId(projectId, "user-1")).thenReturn(user);

        UserMetricsResponse response = membershipService.getUserMetrics(projectId, "user-1");

        Map<String, Object> credits = (Map<String, Object>) response.meta().get("CREDITS");
        Map<String, Object> bonusCredits = (Map<String, Object>) response.meta().get("BONUS_CREDITS");
        assertEquals(0, new BigDecimal("6.00").compareTo((BigDecimal) credits.get("available")));
        assertEquals(0, new BigDecimal("4.00").compareTo((BigDecimal) credits.get("used")));
        assertEquals(0, new BigDecimal("10.00").compareTo((BigDecimal) bonusCredits.get("available")));
    }

    private Charge charge(String code, ChargeModel model, String propertiesJson) {
        BillableMetric metric = new BillableMetric();
        metric.setCode(code);
        Charge charge = new Charge();
        charge.setBillableMetric(metric);
        charge.setChargeModel(model);
        try {
            charge.setProperties(new com.fasterxml.jackson.databind.ObjectMapper().readTree(propertiesJson));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
        return charge;
    }
}
