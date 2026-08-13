package com.dlp.platform.investigation.repository;

import com.dlp.platform.common.model.Evidence;

import java.util.List;
import java.util.Optional;

/**
 * 证据元数据存储抽象（design.md §3.9：调查依赖 OpenSearch）。
 * 记录证据登记哈希、WORM 锁状态与完整性受损标记（Req 15）。
 * <p>实现：{@link InMemoryEvidenceStore}（默认）/ {@code OpenSearchEvidenceStore}（{@code dlp.investigation.evidence-store=opensearch}）。
 */
public interface EvidenceStore {

    /** 登记证据。 */
    void put(Evidence evidence);

    /** 按 (tenant,evidenceId) 取证据。 */
    Optional<Evidence> findById(String tenantId, String evidenceId);

    /** 是否存在。 */
    boolean exists(String tenantId, String evidenceId);

    /** 按案件列证据。 */
    List<Evidence> findByCase(String tenantId, String caseId);

    /** 标记完整性受损（Req 15.2/15.3）。 */
    void markCompromised(String tenantId, String evidenceId);

    /** 是否完整性受损。 */
    boolean isCompromised(String tenantId, String evidenceId);
}
