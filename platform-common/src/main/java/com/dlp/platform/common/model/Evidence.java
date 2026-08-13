package com.dlp.platform.common.model;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.time.Instant;
import java.util.UUID;

/**
 * 证据。元数据存 PG，内容存对象存储（WORM 锁 + SHA-256 哈希，Req 15）。
 */
public record Evidence(
        String evidenceId,
        String caseId,
        String tenantId,
        String objectRef,
        String hash,
        boolean wormLocked,
        Instant retentionExpiry
) {

    public Evidence {
        if (evidenceId == null || evidenceId.isBlank()) {
            evidenceId = UUID.randomUUID().toString();
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Evidence 缺失 tenantId");
        }
        if (objectRef == null || objectRef.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "objectRef 不能为空");
        }
    }

    /** 默认保留期不少于 180 天（Req 15.4）。 */
    public static final int DEFAULT_RETENTION_DAYS = 180;
}
