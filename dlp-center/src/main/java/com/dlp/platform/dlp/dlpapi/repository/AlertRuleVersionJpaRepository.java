package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRuleVersionJpaRepository extends JpaRepository<AlertRuleVersionEntity, String> {
    List<AlertRuleVersionEntity> findByRuleId(String ruleId);
}
