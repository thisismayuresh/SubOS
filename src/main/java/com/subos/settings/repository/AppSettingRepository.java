package com.subos.settings.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.subos.entity.AppSetting;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
