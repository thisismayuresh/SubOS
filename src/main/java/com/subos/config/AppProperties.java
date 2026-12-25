package com.subos.config;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import com.subos.entity.Referral;

@ConfigurationProperties(prefix = "subos")
public record AppProperties(
        Security security,
        Bootstrap bootstrap,
        Referral referral,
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

    public record Bootstrap(
            String defaultProjectName,
            String defaultProjectCurrency,
            String defaultApiKey
    ) {
    }

    public record Referral(
            BigDecimal refereeRewardUnits,
            BigDecimal referrerRewardUnits,
            int maxReferralsPerCustomer
    ) {
    }

    public record Betting(
            BigDecimal minStakeUnits,
            BigDecimal maxStakeUnits,
            BigDecimal maxPayoutUnits,
            int maxActiveBetsPerCustomer,
            BigDecimal minOdds,
            BigDecimal maxOdds,
            int settlementBatchSize,
            String redisChannel
    ) {
    }

    public record Jobs(String membershipLifecycleCron, String bettingEventSchedulerCron) {
    }

    public record Webhook(Duration connectTimeout, Duration readTimeout, boolean enabled) {
    }
}
