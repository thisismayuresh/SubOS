package com.subos.lottery.tax.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.tax.entity.TaxRate;

public interface TaxRateRepository extends JpaRepository<TaxRate, UUID> {

    Optional<TaxRate> findByProjectIdAndCurrency(UUID projectId, String currency);

    List<TaxRate> findAllByProjectIdOrderByCurrencyAsc(UUID projectId);

    boolean existsByProjectIdAndCurrency(UUID projectId, String currency);

    boolean existsByProjectIdAndCurrencyAndIdNot(UUID projectId, String currency, UUID id);
}
