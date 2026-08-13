package com.dlp.platform.compliance.report.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 报表生成任务 JPA 仓库。 */
public interface ReportJobJpaRepository extends JpaRepository<ReportJobEntity, String> {

    /** 按状态查任务（worker 拉 pending）。 */
    List<ReportJobEntity> findByStatusOrderByStartedAtAsc(String status);
}
