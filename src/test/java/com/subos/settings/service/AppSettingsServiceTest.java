package com.subos.settings.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.subos.entity.AppSetting;
import com.subos.settings.repository.AppSettingRepository;
import com.subos.settings.service.AppSettingsService.BettingLimits;
import com.subos.settings.service.AppSettingsService.BootstrapSettings;
import com.subos.settings.service.AppSettingsService.ReferralSettings;

class AppSettingsServiceTest {

    private AppSettingRepository repository;
    private AppSettingsService service;

    @BeforeEach
    void setUp() {
        repository = mock(AppSettingRepository.class);
        service = new AppSettingsService(repository);
    }

    @Test
    void readsSettingsFromDatabase() {
        setting(AppSettingKeys.BOOTSTRAP_DEFAULT_PROJECT_NAME, "custom-project");
        setting(AppSettingKeys.BOOTSTRAP_DEFAULT_PROJECT_CURRENCY, "EUR");
        setting(AppSettingKeys.BOOTSTRAP_DEFAULT_API_KEY, "custom-api-key");
        setting(AppSettingKeys.REFERRAL_REFEREE_REWARD_UNITS, "25");
        setting(AppSettingKeys.REFERRAL_REFERRER_REWARD_UNITS, "50");
        setting(AppSettingKeys.REFERRAL_MAX_REFERRALS_PER_CUSTOMER, "10");
        setting(AppSettingKeys.BETTING_MIN_STAKE_UNITS, "2");
        setting(AppSettingKeys.BETTING_MAX_STAKE_UNITS, "500");
        setting(AppSettingKeys.BETTING_MAX_PAYOUT_UNITS, "5000");
        setting(AppSettingKeys.BETTING_MAX_ACTIVE_BETS_PER_CUSTOMER, "7");
        setting(AppSettingKeys.BETTING_MIN_ODDS, "1.5");
        setting(AppSettingKeys.BETTING_MAX_ODDS, "20");

        BootstrapSettings bootstrap = service.bootstrap();
        assertEquals("custom-project", bootstrap.defaultProjectName());
        assertEquals("EUR", bootstrap.defaultProjectCurrency());
        assertEquals("custom-api-key", bootstrap.defaultApiKey());

        ReferralSettings referral = service.referral();
        assertEquals(new BigDecimal("25"), referral.refereeRewardUnits());
        assertEquals(new BigDecimal("50"), referral.referrerRewardUnits());
        assertEquals(10, referral.maxReferralsPerCustomer());

        BettingLimits betting = service.betting();
        assertEquals(new BigDecimal("2"), betting.minStakeUnits());
        assertEquals(new BigDecimal("500"), betting.maxStakeUnits());
        assertEquals(new BigDecimal("5000"), betting.maxPayoutUnits());
        assertEquals(7, betting.maxActiveBetsPerCustomer());
        assertEquals(new BigDecimal("1.5"), betting.minOdds());
        assertEquals(new BigDecimal("20"), betting.maxOdds());
    }

    @Test
    void fallsBackToDefaultsWhenSettingsAreMissing() {
        when(repository.findById(anyString())).thenReturn(Optional.empty());

        BootstrapSettings bootstrap = service.bootstrap();
        assertEquals("default", bootstrap.defaultProjectName());
        assertEquals("USD", bootstrap.defaultProjectCurrency());
        assertEquals("subos-local-api-key", bootstrap.defaultApiKey());

        ReferralSettings referral = service.referral();
        assertEquals(new BigDecimal("100"), referral.refereeRewardUnits());
        assertEquals(new BigDecimal("100"), referral.referrerRewardUnits());
        assertEquals(1000, referral.maxReferralsPerCustomer());

        BettingLimits betting = service.betting();
        assertEquals(BigDecimal.ONE, betting.minStakeUnits());
        assertEquals(new BigDecimal("100000"), betting.maxStakeUnits());
        assertEquals(new BigDecimal("1000000"), betting.maxPayoutUnits());
        assertEquals(50, betting.maxActiveBetsPerCustomer());
        assertEquals(new BigDecimal("1.01"), betting.minOdds());
        assertEquals(new BigDecimal("1000"), betting.maxOdds());
    }

    private void setting(String key, String value) {
        AppSetting setting = mock(AppSetting.class);
        when(setting.getSettingValue()).thenReturn(value);
        when(repository.findById(key)).thenReturn(Optional.of(setting));
    }
}
