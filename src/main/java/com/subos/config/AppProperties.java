package com.subos.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "subos")
public record AppProperties(
        Security security,
        Betting betting,
        Jobs jobs,
        Webhook webhook
) {

    public record Security(
            String apiKeyHeader,
            String projectHeader,
            String jwtSecret,
            Duration jwtExpiration
    ) {
    }

    public record Betting(
            int settlementBatchSize,
            String redisChannel
    ) {
    }

    public record Jobs(String membershipLifecycleCron, String bettingEventSchedulerCron) {
    }

    public record Webhook(Duration connectTimeout, Duration readTimeout, boolean enabled) {
    }
}
