package com.subos.lottery.tax.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.common.util.MoneyUtils;
import com.subos.lottery.tax.dto.TaxDtos.TaxCalculation;
import com.subos.lottery.tax.dto.TaxDtos.TaxRateResponse;
import com.subos.lottery.tax.dto.TaxDtos.UpsertTaxRateRequest;
import com.subos.lottery.tax.entity.TaxRate;
import com.subos.lottery.tax.repository.TaxRateRepository;

@Service
public class TaxService {

    private final TaxRateRepository taxRateRepository;

    public TaxService(TaxRateRepository taxRateRepository) {
        this.taxRateRepository = taxRateRepository;
    }

    @Transactional
    public TaxRateResponse create(UUID projectId, UpsertTaxRateRequest request) {
        String currency = normalizeCurrency(request.currency());
        if (taxRateRepository.existsByProjectIdAndCurrency(projectId, currency)) {
            throw new ConflictException("A tax rate already exists for currency " + currency);
        }
        TaxRate rate = new TaxRate();
        rate.setProjectId(projectId);
        rate.setCurrency(currency);
        rate.setLabel(request.label().trim());
        rate.setPercentage(MoneyUtils.scale(request.percentage()));
        return TaxRateResponse.from(taxRateRepository.save(rate));
    }

    @Transactional(readOnly = true)
    public List<TaxRateResponse> list(UUID projectId) {
        return taxRateRepository.findAllByProjectIdOrderByCurrencyAsc(projectId)
                .stream()
                .map(TaxRateResponse::from)
                .toList();
    }

    @Transactional
    public TaxRateResponse update(UUID projectId, UUID taxRateId, UpsertTaxRateRequest request) {
        TaxRate rate = taxRateRepository.findById(taxRateId)
                .filter(item -> item.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Tax rate not found: " + taxRateId));
        String currency = normalizeCurrency(request.currency());
        if (taxRateRepository.existsByProjectIdAndCurrencyAndIdNot(projectId, currency, taxRateId)) {
            throw new ConflictException("A tax rate already exists for currency " + currency);
        }
        rate.setCurrency(currency);
        rate.setLabel(request.label().trim());
        rate.setPercentage(MoneyUtils.scale(request.percentage()));
        return TaxRateResponse.from(taxRateRepository.save(rate));
    }

    @Transactional
    public void delete(UUID projectId, UUID taxRateId) {
        TaxRate rate = taxRateRepository.findById(taxRateId)
                .filter(item -> item.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Tax rate not found: " + taxRateId));
        taxRateRepository.delete(rate);
    }

    @Transactional(readOnly = true)
    public TaxCalculation calculate(UUID projectId, String currency, BigDecimal taxableAmount) {
        String normalizedCurrency = normalizeCurrency(currency);
        BigDecimal safeAmount = taxableAmount == null ? MoneyUtils.zero() : MoneyUtils.scale(taxableAmount);
        return taxRateRepository.findByProjectIdAndCurrency(projectId, normalizedCurrency)
                .map(rate -> {
                    BigDecimal tax = MoneyUtils.scale(
                            safeAmount.multiply(rate.getPercentage())
                                    .divide(BigDecimal.valueOf(100), 6, MoneyUtils.ROUNDING)
                    );
                    return new TaxCalculation(rate.getLabel(), rate.getPercentage(), tax);
                })
                .orElseGet(() -> new TaxCalculation("Tax", MoneyUtils.zero(), MoneyUtils.zero()));
    }

    public String normalizeCurrency(String currency) {
        if (!StringUtils.hasText(currency) || currency.trim().length() != 3) {
            throw new ValidationException("Currency must be a 3-letter ISO code.");
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }
}
