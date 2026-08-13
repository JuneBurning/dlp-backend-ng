package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;

import java.util.List;
import java.util.Optional;

/**
 * 告警存储接缝（ES + ClickHouse 抽象，Req 5）。
 * 被 stream-processor（写入检测告警）与 xdr-service（查询/关联）使用。
 */
public interface AlertStore {

    void persist(Alert alert);

    Page<Alert> search(String tenantId, AlertQuery query, PageRequest page);

    Optional<Alert> findById(String tenantId, String alertId);

    /** 批量按 id 查询（仅返回存在的），用于 XDR correlate 存在性校验（Req 5.4）。 */
    List<Alert> findByIds(String tenantId, List<String> alertIds);

    /** 更新告警状态（DLP handleEvent 用）。返回是否找到并更新。 */
    boolean updateStatus(String tenantId, String alertId, AlertStatus newStatus);
}
