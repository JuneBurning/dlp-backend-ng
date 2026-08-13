package com.dlp.platform.etl;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.Topics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端测试（默认 in-mem EventBus）：
 * <ul>
 *   <li>HTTP push：POST 一条 SIEM 事件到 /api/dlp/etl/ingest，断言规范化 {@link TelemetryEvent}
 *       落到 {@link Topics#rawEvents(String)}（stream-processor 交接契约）。</li>
 *   <li>事件驱动：向 {@link Topics#EXTERNAL_EVENTS} 推一条消息，EventBusSource 订阅后 push 进 EtlHandler，
 *       断言同样落到 raw-events-&lt;channel&gt;。</li>
 * </ul>
 * 关闭后台调度避免与 @SpringBootTest 上下文竞态。
 * <p>不调用 {@code bus.clear()}（会清空 EventBusSource 的订阅）；改用按 eventId 断言存在性。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "dlp.etl.scheduling-enabled=false"
})
class EtlEndToEndTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EventBus eventBus;

    @Test
    void ingestFlowsThroughPipelineToRawEvents() throws Exception {
        InMemoryEventBus bus = (InMemoryEventBus) eventBus;

        String body = "{\"eventId\":\"e2e-1\",\"host\":\"win-srv-01\",\"user\":\"admin\","
                + "\"ip\":\"10.0.0.1\",\"event\":\"login_failed\"}";

        mvc.perform(post("/api/dlp/etl/ingest")
                        .header(ApiConstants.HEADER_TENANT_ID, "tenant-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        TelemetryEvent evt = findEvent(bus, Topics.rawEvents("network"), "e2e-1");
        assertThat(evt).isNotNull();
        assertThat(evt.tenantId()).isEqualTo("tenant-a");
        assertThat(evt.channel().getCode()).isEqualTo("network");
        assertThat(evt.source().ip()).isEqualTo("10.0.0.1");
    }

    @Test
    void ingestViaEventBusSourceTopicAlsoPublishesToRawEvents() {
        InMemoryEventBus bus = (InMemoryEventBus) eventBus;

        // 模拟外部系统向 EXTERNAL_EVENTS 推消息（EventBusSource 订阅后 push 进 EtlHandler）
        bus.publish(Topics.EXTERNAL_EVENTS, "tenant-b", "tenant-b",
                "{\"eventId\":\"e2e-2\",\"host\":\"h\",\"channel\":\"file\"}");

        TelemetryEvent evt = findEvent(bus, Topics.rawEvents("file"), "e2e-2");
        assertThat(evt).isNotNull();
        assertThat(evt.tenantId()).isEqualTo("tenant-b");
        assertThat(evt.channel().getCode()).isEqualTo("file");
    }

    /** 在某 topic 历史中按 eventId 查找规范化事件。 */
    private static TelemetryEvent findEvent(InMemoryEventBus bus, String topic, String eventId) {
        for (EventBusMessage m : bus.history(topic)) {
            if (m.payload() instanceof TelemetryEvent e && eventId.equals(e.eventId())) {
                return e;
            }
        }
        return null;
    }
}
