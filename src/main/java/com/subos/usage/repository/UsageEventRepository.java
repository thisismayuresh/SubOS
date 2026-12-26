package com.subos.usage.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.entity.UsageEvent;

public interface UsageEventRepository extends JpaRepository<UsageEvent, UUID> {
}
