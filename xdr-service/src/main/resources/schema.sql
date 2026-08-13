-- XDR 服务域 schema（design.md §3.5 XDR 检测服务域）
-- 单表 JSON 载荷设计：18 类数据以 kind 区分，payload 存完整 JSON（匹配前端 TS 契约形状）。
-- item 类（realtime/queue/correlation/rule/hunt_*/saved_query/shared_query/mitre/endpoint_asset/network_session/ids_alert）
--   由服务层加载 (tenant,kind) 全量后在内存过滤/分页/算 stats·facets（数据量小）。
-- blob 类（host_detail/process_memory/behavior/sandbox/cloud_container/cloud_discovery/cloud_serverless）
--   单行即完整响应，服务层直接返回 payload（部分与 GraphStore/TimeSeriesStore 合并）。
-- 多租户：所有数据带 tenant_id 隔离键（design.md §5 多租户隔离）。

CREATE TABLE IF NOT EXISTS xdr_data (
    id        VARCHAR(96)  NOT NULL,
    tenant_id VARCHAR(64)  NOT NULL,
    kind      VARCHAR(48)  NOT NULL,
    seq       INT          NOT NULL DEFAULT 0,
    payload   TEXT,
    CONSTRAINT pk_xdr_data PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_xdr_data_tenant_kind ON xdr_data (tenant_id, kind);
