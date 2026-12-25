package com.subos.settings.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.subos.entity.AppSetting;
import com.subos.settings.repository.AppSettingRepository;

@Service
public class AppSettingsService {

    private final AppSettingRepository repository;

    public AppSettingsService(AppSettingRepository repository) {
        this.repository = repository;
    }

    public BootstrapSettings bootstrap() {
        return new BootstrapSettings(
                string(AppSettingKeys.BOOTSTRAP_DEFAULT_PROJECT_NAME, "default"),
                string(AppSettingKeys.BOOTSTRAP_DEFAULT_PROJECT_CURRENCY, "USD"),
                string(AppSettingKeys.BOOTSTRAP_DEFAULT_API_KEY, "subos-local-api-key")
        );
    }

    public ReferralSettings referral() {
        return new ReferralSettings(
                decimal(AppSettingKeys.REFERRAL_REFEREE_REWARD_UNITS, "100"),
                decimal(AppSettingKeys.REFERRAL_REFERRER_REWARD_UNITS, "100"),
                integer(AppSettingKeys.REFERRAL_MAX_REFERRALS_PER_CUSTOMER, "1000")
        );
    }

    public BettingLimits betting() {
        return new BettingLimits(
                decimal(AppSettingKeys.BETTING_MIN_STAKE_UNITS, "1"),
                decimal(AppSettingKeys.BETTING_MAX_STAKE_UNITS, "100000"),
                decimal(AppSettingKeys.BETTING_MAX_PAYOUT_UNITS, "1000000"),
                integer(AppSettingKeys.BETTING_MAX_ACTIVE_BETS_PER_CUSTOMER, "50"),
                decimal(AppSettingKeys.BETTING_MIN_ODDS, "1.01"),
                decimal(AppSettingKeys.BETTING_MAX_ODDS, "1000")
        );
    }

    private String string(String key, String defaultValue) {
        return repository.findById(key)
                .map(AppSetting::getSettingValue)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .orElse(defaultValue);
    }

    private BigDecimal decimal(String key, String defaultValue) {
        String raw = string(key, defaultValue);
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("App setting '" + key + "' must be a decimal: " + raw, exception);
        }
    }

    private int integer(String key, String defaultValue) {
        String raw = string(key, defaultValue);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("App setting '" + key + "' must be an integer: " + raw, exception);
        }
    }

    public record BootstrapSettings(
            String defaultProjectName,
            String defaultProjectCurrency,
            String defaultApiKey
    ) {
    }

    public record ReferralSettings(
            BigDecimal refereeRewardUnits,
            BigDecimal referrerRewardUnits,
            int maxReferralsPerCustomer
    ) {
    }

    public record BettingLimits(
            BigDecimal minStakeUnits,
            BigDecimal maxStakeUnits,
            BigDecimal maxPayoutUnits,
            int maxActiveBetsPerCustomer,
            BigDecimal minOdds,
            BigDecimal maxOdds
    ) {
    }
}
