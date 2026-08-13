package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentAlertJpaRepository extends JpaRepository<IncidentAlertEntity, IncidentAlertEntity.PK> {
    List<IncidentAlertEntity> findByIncidentId(String incidentId);

    List<IncidentAlertEntity> findByAlertId(String alertId);
}
