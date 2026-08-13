package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertTimelineJpaRepository extends JpaRepository<AlertTimelineEntity, String> {
    List<AlertTimelineEntity> findByAlertId(String alertId);
}
