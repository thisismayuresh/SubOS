package com.subos.lottery.membership.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.subos.lottery.common.exception.ApiException;
import com.subos.lottery.membership.dto.MembershipDtos.BulkCancelItem;
import com.subos.lottery.membership.enums.CancellationMode;

@Service
public class SubscriptionBulkService {

    private final MembershipService membershipService;

    public SubscriptionBulkService(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    public List<BulkCancelItem> bulkCancelImmediate(UUID projectId, List<String> externalIds) {
        List<BulkCancelItem> results = new ArrayList<>();
        for (String externalId : externalIds) {
            try {
                membershipService.cancelSubscription(projectId, externalId, CancellationMode.IMMEDIATE.name());
                results.add(new BulkCancelItem(externalId, true, "Canceled"));
            } catch (ApiException exception) {
                results.add(new BulkCancelItem(externalId, false, exception.getMessage()));
            } catch (RuntimeException exception) {
                results.add(new BulkCancelItem(externalId, false, "Unable to cancel subscription."));
            }
        }
        return results;
    }
}
