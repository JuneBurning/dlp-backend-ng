package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertCommentJpaRepository extends JpaRepository<AlertCommentEntity, String> {
    List<AlertCommentEntity> findByAlertId(String alertId);
}
