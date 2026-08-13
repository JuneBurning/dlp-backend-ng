package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.detection.TextEmbedding;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.storage.VectorStore;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 向量索引器（合并运行时）。订阅 alert-events → 每条检测告警生成伪嵌入（ruleId+severity）
 * 写入 VectorStore（Milvus 抽象），供 AI 证据分析 `getDlpAiEvidenceAnalysis` 真相似检索（非罐头）。
 */
@Component
public class VectorIndexer {

    private final EventBus eventBus;
    private final VectorStore vectorStore;

    public VectorIndexer(EventBus eventBus, VectorStore vectorStore) {
        this.eventBus = eventBus;
        this.vectorStore = vectorStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.ALERT_EVENTS, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (message.payload() instanceof Alert alert) {
            float[] vec = TextEmbedding.embed(alert.ruleId() + ":" + alert.severity().getCode());
            vectorStore.upsert(alert.tenantId(), alert.alertId(), vec,
                    Map.of("alertId", alert.alertId(), "ruleId", alert.ruleId(),
                            "severity", alert.severity().getCode(), "domain", alert.domain()));
        }
    }
}
