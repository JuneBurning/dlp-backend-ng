package com.dlp.platform.xdr.xdrapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface XdrDataRepository extends JpaRepository<XdrDataEntity, String> {

    /** 某租户某类数据的全部行（按 seq 升序，保证稳定顺序）。 */
    List<XdrDataEntity> findByTenantIdAndKindOrderBySeqAsc(String tenantId, String kind);

    /** blob 类取该 kind 唯一行。 */
    Optional<XdrDataEntity> findFirstByTenantIdAndKind(String tenantId, String kind);

    long countByTenantIdAndKind(String tenantId, String kind);
}
