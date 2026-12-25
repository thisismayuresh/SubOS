package com.subos.lottery.membership.job;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.subos.lottery.common.locking.DistributedLockService;
import com.subos.lottery.membership.entity.Membership;
import com.subos.lottery.membership.service.MembershipService;

@Component
public class MembershipLifecycleJob {

    private static final Logger log = LoggerFactory.getLogger(MembershipLifecycleJob.class);
    private static final int MAX_BATCHES = 1000;

    private final MembershipService membershipService;
    private final DistributedLockService distributedLockService;

    public MembershipLifecycleJob(MembershipService membershipService, DistributedLockService distributedLockService) {
        this.membershipService = membershipService;
        this.distributedLockService = distributedLockService;
    }

    @Scheduled(cron = "${subos.jobs.membership-lifecycle-cron:0 15 2 * * *}")
    public void expireDueMemberships() {
        distributedLockService.runWithLock("jobs:membership-lifecycle", Duration.ofMinutes(10), () -> {
            int totalExpired = 0;
            for (int batch = 0; batch < MAX_BATCHES; batch++) {
                int expired = membershipService.expireDueMemberships();
                if (expired == 0) {
                    break;
                }
                totalExpired += expired;
            }
            if (totalExpired > 0) {
                log.info("Membership lifecycle job expired {} membership(s).", totalExpired);
            }
        });
    }
}
