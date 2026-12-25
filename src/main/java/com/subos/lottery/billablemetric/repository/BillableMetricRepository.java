package com.subos.lottery.billablemetric.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.billablemetric.entity.BillableMetric;

public interface BillableMetricRepository extends JpaRepository<BillableMetric, UUID> {

    List<BillableMetric> findAllByProjectId(UUID projectId);

    Optional<BillableMetric> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<BillableMetric> findByProjectIdAndCode(UUID projectId, String code);

    boolean existsByProjectIdAndCode(UUID projectId, String code);

    boolean existsByProjectIdAndCodeAndIdNot(UUID projectId, String code, UUID id);
}
