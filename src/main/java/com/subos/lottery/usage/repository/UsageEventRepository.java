package com.subos.lottery.usage.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.subos.lottery.usage.entity.UsageEvent;

public interface UsageEventRepository extends JpaRepository<UsageEvent, UUID> {
}
