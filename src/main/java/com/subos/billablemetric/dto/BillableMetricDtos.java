package com.subos.billablemetric.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.subos.billablemetric.enums.ChargeModel;
import com.subos.entity.BillableMetric;

public final class BillableMetricDtos {

    private BillableMetricDtos() {
    }

    public record CreateBillableMetricRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 80) String code,
            ChargeModel type,
            Boolean invoiceable,
            @Size(max = 120) String aggregationProperty,
            Boolean resetOnRenewal
    ) {
    }

    public record UpdateBillableMetricRequest(
            @Size(max = 120) String name,
            @Size(max = 80) String code,
            ChargeModel type,
            Boolean invoiceable,
            @Size(max = 120) String aggregationProperty,
            Boolean resetOnRenewal
    ) {
    }

    public record BillableMetricResponse(
            UUID id,
            String name,
            String code,
            ChargeModel type,
            boolean invoiceable,
            String aggregationProperty,
            boolean resetOnRenewal,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static BillableMetricResponse from(BillableMetric metric) {
            return new BillableMetricResponse(
                    metric.getId(),
                    metric.getName(),
                    metric.getCode(),
                    metric.getType(),
                    metric.isInvoiceable(),
                    metric.getAggregationProperty(),
                    metric.isResetOnRenewal(),
                    metric.getCreatedAt(),
                    metric.getUpdatedAt()
            );
        }
    }
}
