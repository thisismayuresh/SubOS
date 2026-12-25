package com.subos.lottery.webhook.job;

import java.time.Duration;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.subos.lottery.common.locking.DistributedLockService;
import com.subos.lottery.config.AppProperties;
import com.subos.lottery.webhook.service.WebhookService;

@Component
public class WebhookDeliveryJob {

    private final WebhookService webhookService;
    private final DistributedLockService distributedLockService;
    private final AppProperties appProperties;

    public WebhookDeliveryJob(
            WebhookService webhookService,
            DistributedLockService distributedLockService,
            AppProperties appProperties
    ) {
        this.webhookService = webhookService;
        this.distributedLockService = distributedLockService;
        this.appProperties = appProperties;
    }

    @Scheduled(fixedDelayString = "${subos.jobs.webhook-delivery-delay-ms:5000}")
    public void deliverPendingWebhooks() {
        if (!appProperties.webhook().enabled()) {
            return;
        }
        distributedLockService.runWithLock(
                "jobs:webhook-delivery",
                Duration.ofSeconds(30),
                webhookService::deliverDue
        );
    }
}
