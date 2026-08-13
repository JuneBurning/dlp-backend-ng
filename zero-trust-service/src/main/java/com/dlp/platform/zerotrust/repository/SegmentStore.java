package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Segment;

import java.util.List;

/**
 * 网段存储接缝（design.md §7：微隔离网段配置）。内存实现为默认兜底（测试），
 * 真实实现对接 PostgreSQL（dlp.zerotrust.segment.provider=jpa）。
 */
public interface SegmentStore {

    /** 写入/更新网段。 */
    void put(Segment s);

    /** 列出某租户全部网段。 */
    List<Segment> findByTenant(String tenantId);
}
