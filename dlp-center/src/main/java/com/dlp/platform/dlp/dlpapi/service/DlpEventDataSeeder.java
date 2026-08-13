package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.EventSink;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.storage.VectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * DLP 事件种子装载器：启动时向中间件抽象注入代表数据（design.md §3.4 DLP 事件即 Alert；§3.3 审计六通道=ES）。
 * - AlertStore（ES 抽象）：8 条事件告警（不同 severity/status/channel）。
 * - ObjectStore（MinIO 抽象）：每事件的证据快照（供调查工作台读取）。
 * - VectorStore（Milvus 抽象）：每事件的语义向量（供 AI 证据分析检索）。
 * - EventSink/EventSearchStore（ES 抽象）：六通道审计遥测事件（供通道/文件审计检索）。
 *
 * 真数据流改造后：仅当模拟 agent 关闭时（dlp.simulator.enabled=false 或未设，即测试/离线）启用——
 * 测试无模拟 agent，seeder 注入代表数据供 @SpringBootTest 断言；
 * 真跑（dlp-center application.yml 设 dlp.simulator.enabled=true）时 seeder 让位——
 * AlertStore 由真检测管线（模拟 agent→ingest→raw-events→flink-jobs）产出真告警，非种子。
 */
@Component
@Order(20)
@ConditionalOnProperty(name = "dlp.simulator.enabled", havingValue = "false", matchIfMissing = true)
public class DlpEventDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DlpEventDataSeeder.class);
    private static final String TENANT = "t-default";

    private final AlertStore alertStore;
    private final ObjectStore objectStore;
    private final VectorStore vectorStore;
    private final EventSink eventSink;

    public DlpEventDataSeeder(AlertStore alertStore, ObjectStore objectStore, VectorStore vectorStore,
                              EventSink eventSink) {
        this.alertStore = alertStore;
        this.objectStore = objectStore;
        this.vectorStore = vectorStore;
        this.eventSink = eventSink;
    }

    @Override
    public void run(ApplicationArguments args) {
        Object[][] seeds = {
                {"e-001", "p-001", AlertSeverity.HIGH, 78.0, AlertStatus.NEW, "email"},
                {"e-002", "p-003", AlertSeverity.CRITICAL, 92.0, AlertStatus.INVESTIGATING, "im"},
                {"e-003", "p-002", AlertSeverity.HIGH, 81.0, AlertStatus.NEW, "network"},
                {"e-004", "p-006", AlertSeverity.MEDIUM, 55.0, AlertStatus.CLOSED, "device"},
                {"e-005", "p-007", AlertSeverity.CRITICAL, 95.0, AlertStatus.NEW, "device"},
                {"e-006", "p-001", AlertSeverity.MEDIUM, 48.0, AlertStatus.INVESTIGATING, "email"},
                {"e-007", "p-016", AlertSeverity.HIGH, 74.0, AlertStatus.CLOSED, "external_ai"},
                {"e-008", "p-003", AlertSeverity.LOW, 22.0, AlertStatus.NEW, "screen"}
        };
        RandomGenerator rng = RandomGenerator.getDefault();
        for (Object[] s : seeds) {
            String id = (String) s[0];
            Alert alert = new Alert(id, TENANT, (String) s[1], (AlertSeverity) s[2],
                    (Double) s[3], List.of("raw-" + id), (AlertStatus) s[4], (String) s[5]);
            alertStore.persist(alert);

            // 对象存储：证据快照
            String evidenceJson = "{\"eventId\":\"" + id + "\",\"type\":\"screen_recording\","
                    + "\"detail\":\"事件 " + id + " 的录屏与文件操作证据\"}";
            objectStore.put(TENANT, "evidence/" + id, evidenceJson.getBytes(StandardCharsets.UTF_8));

            // 向量库：事件语义向量（供 AI 证据分析 topK 检索）
            float[] vec = new float[8];
            for (int i = 0; i < vec.length; i++) {
                vec[i] = rng.nextFloat();
            }
            vectorStore.upsert(TENANT, id, vec, Map.of("eventId", id, "severity",
                    ((AlertSeverity) s[2]).getCode()));
        }
        seedAuditEvents();
        log.info("DLP 事件种子装载完成：{} 条事件（AlertStore+ObjectStore+VectorStore）", seeds.length);
    }

    /** 六通道审计遥测事件（EventSearchStore 检索用）。 */
    private void seedAuditEvents() {
        Object[][] evs = {
                {Channel.DEVICE, "a-usb-1", "USB 拷贝敏感文档", "device", "high", "block", "u-alice", "host-fin-01"},
                {Channel.DEVICE, "a-proc-1", "未授权进程启动", "device", "medium", "alert", "u-bob", "host-dev-02"},
                {Channel.EMAIL, "a-mail-1", "外发财务报表", "email", "high", "block", "u-alice", "host-fin-01"},
                {Channel.EMAIL, "a-mail-2", "邮件附件含 PII", "email", "medium", "allow", "u-carol", "host-hr-01"},
                {Channel.IM, "a-im-1", "IM 传输身份证号", "im", "high", "alert", "u-dave", "host-dev-03"},
                {Channel.NETWORK, "a-net-1", "上传源码至云盘", "network", "critical", "block", "u-bob", "host-dev-02"},
                {Channel.NETWORK, "a-net-2", "大流量外传", "network", "medium", "alert", "u-eve", "host-rd-04"},
                {Channel.SCREEN, "a-scr-1", "敏感界面截屏", "screen", "low", "allow", "u-frank", "host-fin-01"},
                {Channel.FILE, "a-file-1", "/财务/年报.xlsx", "write", "L3", "block", "u-alice", "host-fin-01"},
                {Channel.FILE, "a-file-2", "/docs/名单.txt", "copy", "L2", "alert", "u-carol", "host-hr-01"},
                {Channel.FILE, "a-file-3", "/tmp/notes.md", "read", "L1", "allow", "u-bob", "host-dev-02"},
                {Channel.FILE, "a-file-4", "/secret/key.pem", "delete", "L3", "block", "u-dave", "host-dev-03"}
        };
        for (Object[] e : evs) {
            TelemetryEvent ev = new TelemetryEvent(
                    (String) e[1], TENANT, (Channel) e[0], Instant.now(),
                    new TelemetryEvent.EventSource((String) e[1], (String) e[7], (String) e[6], "10.0.0." + (e[7].hashCode() & 0xFF)),
                    Map.of("title", e[2], "action", e[4], "filePath", e[2], "result", e[5],
                            "risk", e[4], "channel", e[3]),
                    Map.of("risk", String.valueOf(e[4]), "status", String.valueOf(e[5]), "user", (String) e[6]));
            eventSink.persist(ev);
        }
    }
}
