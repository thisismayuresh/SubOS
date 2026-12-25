package com.subos.lottery.betting.job;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.subos.lottery.common.locking.DistributedLockService;
import com.subos.lottery.betting.service.BettingService;

@Component
public class BettingEventSchedulerJob {

    private static final Logger log = LoggerFactory.getLogger(BettingEventSchedulerJob.class);

    private final BettingService bettingService;
    private final DistributedLockService distributedLockService;

    public BettingEventSchedulerJob(BettingService bettingService, DistributedLockService distributedLockService) {
        this.bettingService = bettingService;
        this.distributedLockService = distributedLockService;
    }

    @Scheduled(cron = "${subos.jobs.betting-event-scheduler-cron:0 * * * * *}")
    public void closeDueEvents() {
        distributedLockService.runWithLock(
                "jobs:betting-event-scheduler",
                Duration.ofSeconds(55),
                () -> {
                    int closed = bettingService.closeDueEvents();
                    if (closed > 0) {
                        log.info("Betting event scheduler closed {} event(s).", closed);
                    }
                }
        );
    }
}
