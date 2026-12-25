package com.subos.lottery.billablemetric.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.subos.lottery.billablemetric.dto.BillableMetricDtos.BillableMetricResponse;
import com.subos.lottery.billablemetric.dto.BillableMetricDtos.CreateBillableMetricRequest;
import com.subos.lottery.billablemetric.dto.BillableMetricDtos.UpdateBillableMetricRequest;
import com.subos.lottery.common.exception.ConflictException;
import com.subos.lottery.common.exception.ResourceNotFoundException;
import com.subos.lottery.common.exception.ValidationException;
import com.subos.lottery.plans.repository.ChargeRepository;
import com.subos.lottery.billablemetric.entity.BillableMetric;
import com.subos.lottery.billablemetric.repository.BillableMetricRepository;

@Service
public class BillableMetricService {

    private final BillableMetricRepository billableMetricRepository;
    private final ChargeRepository chargeRepository;

    public BillableMetricService(
            BillableMetricRepository billableMetricRepository,
            ChargeRepository chargeRepository
    ) {
        this.billableMetricRepository = billableMetricRepository;
        this.chargeRepository = chargeRepository;
    }

    @Transactional
    public BillableMetricResponse create(UUID projectId, CreateBillableMetricRequest request) {
        String normalizedCode = normalizeCode(request.code());
        if (billableMetricRepository.existsByProjectIdAndCode(projectId, normalizedCode)) {
            throw new ConflictException("Billable metric code already exists: " + normalizedCode);
        }

        BillableMetric metric = new BillableMetric();
        metric.setProjectId(projectId);
        metric.setName(request.name().trim());
        metric.setCode(normalizedCode);
        metric.setInvoiceable(request.invoiceable() == null || request.invoiceable());
        metric.setAggregationProperty(trimToNull(request.aggregationProperty()));
        metric.setResetOnRenewal(request.resetOnRenewal() == null || request.resetOnRenewal());
        return BillableMetricResponse.from(billableMetricRepository.save(metric));
    }

    @Transactional(readOnly = true)
    public List<BillableMetricResponse> list(UUID projectId) {
        return billableMetricRepository.findAllByProjectId(projectId)
                .stream()
                .map(BillableMetricResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public BillableMetricResponse get(UUID projectId, UUID metricId) {
        return BillableMetricResponse.from(requireMetric(projectId, metricId));
    }

    @Transactional
    public BillableMetricResponse update(UUID projectId, UUID metricId, UpdateBillableMetricRequest request) {
        BillableMetric metric = requireMetric(projectId, metricId);

        if (request.code() != null) {
            String normalizedCode = normalizeCode(request.code());
            if (billableMetricRepository.existsByProjectIdAndCodeAndIdNot(projectId, normalizedCode, metricId)) {
                throw new ConflictException("Billable metric code already exists: " + normalizedCode);
            }
            metric.setCode(normalizedCode);
        }
        if (request.name() != null) {
            metric.setName(request.name().trim());
        }
        if (request.invoiceable() != null) {
            metric.setInvoiceable(request.invoiceable());
        }
        if (request.aggregationProperty() != null) {
            metric.setAggregationProperty(trimToNull(request.aggregationProperty()));
        }
        if (request.resetOnRenewal() != null) {
            metric.setResetOnRenewal(request.resetOnRenewal());
        }

        return BillableMetricResponse.from(billableMetricRepository.save(metric));
    }

    @Transactional
    public void delete(UUID projectId, UUID metricId) {
        BillableMetric metric = requireMetric(projectId, metricId);
        if (chargeRepository.existsByBillableMetricId(metricId)) {
            throw new ConflictException(
                    "Billable metric is attached to one or more plans. Detach its charges before deleting it."
            );
        }
        billableMetricRepository.delete(metric);
    }

    @Transactional(readOnly = true)
    public BillableMetric requireMetric(UUID projectId, UUID metricId) {
        return billableMetricRepository.findByIdAndProjectId(metricId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Billable metric not found: " + metricId));
    }

    @Transactional(readOnly = true)
    public BillableMetric requireByCode(UUID projectId, String code) {
        String normalizedCode = normalizeCode(code);
        return billableMetricRepository.findByProjectIdAndCode(projectId, normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Billable metric not found: " + normalizedCode));
    }

    private String normalizeCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new ValidationException("Billable metric code must not be blank.");
        }
        return code.trim();
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
