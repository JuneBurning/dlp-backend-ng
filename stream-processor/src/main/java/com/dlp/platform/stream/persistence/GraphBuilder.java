package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.GraphStore;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.Instant;

/**
 * 图谱写入器（合并运行时）。订阅 raw-events-* → 把 agent 文件操作建关系边
 * （user→file，relType=transfer）写入 GraphStore（图数据库抽象），供数据流 sankey/risk-paths
 * 从真图派生（非罐头）。
 */
@Component
public class GraphBuilder {

    private final EventBus eventBus;
    private final GraphStore graphStore;

    public GraphBuilder(EventBus eventBus, GraphStore graphStore) {
        this.eventBus = eventBus;
        this.graphStore = graphStore;
    }

    @PostConstruct
    public void subscribe() {
        // 订阅全部 raw-events 通道，取 file 通道建图
        for (Channel ch : Channel.values()) {
            eventBus.subscribe(com.dlp.platform.common.storage.Topics.rawEvents(ch.getCode()), this::onMessage);
        }
    }

    private void onMessage(EventBusMessage message) {
        if (message.payload() instanceof TelemetryEvent ev && ev.channel() == Channel.FILE) {
            String user = ev.source() != null ? ev.source().user() : null;
            String host = ev.source() != null ? ev.source().host() : null;
            Object filePath = ev.payload().get("filePath");
            String tenantId = ev.tenantId();
            if (user != null && filePath != null) {
                graphStore.addRelationship(new Relationship(
                        "user:" + user, "file:" + filePath, tenantId, RelType.TRANSFER, 1.0, Instant.now()));
            }
            if (host != null && user != null) {
                graphStore.addRelationship(new Relationship(
                        "host:" + host, "user:" + user, tenantId, RelType.ACCESS, 1.0, Instant.now()));
            }
        }
    }
}
