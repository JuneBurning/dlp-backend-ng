package com.dlp.platform.ingest.simulator;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.ingest.api.IngestBatchRequest;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.ingest.service.IngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内置模拟 Agent（合并运行时）。
 * 启动（ApplicationRunner，在 schema.sql 建表后）注册 5 个终端 Agent（持久化到 ingest_agents）+ 缓存令牌；
 * @Scheduled 周期上报 file 通道遥测（含敏感内容：身份证/手机号/财务/源代码/AKIA）→
 * 经 IngestService→EventBus(raw-events-file)→flink-jobs(CEP/规则引擎→alert-events) 真管线，
 * 产出真检测告警（DLP 事件中心读 AlertStore 即见真告警，非种子）。
 *
 * 默认关闭（dlp.simulator.enabled=true 时启用，dlp-center 合并运行时配置开启）。
 * enroll 用 ApplicationRunner（非 @PostConstruct）确保在 schema.sql 执行后建表再注册。
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "dlp.simulator.enabled", havingValue = "true", matchIfMissing = false)
public class AgentSimulator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentSimulator.class);
    private static final String TENANT = "t-default";

    private final IngestService ingestService;
    private final Map<String, String> agentTokens = new ConcurrentHashMap<>(); // agentId → token

    public AgentSimulator(IngestService ingestService) {
        this.ingestService = ingestService;
    }

    @Override
    public void run(ApplicationArguments args) {
        withTenant(() -> {
            register("agent-fin-01", "host-fin-01", "Windows 11", "1.0.0");
            register("agent-fin-02", "host-fin-02", "Windows 11", "1.0.0");
            register("agent-rd-02", "host-rd-02", "Ubuntu 22.04", "1.0.0");
            register("agent-hr-01", "host-hr-01", "macOS 14", "1.0.0");
            register("agent-legal-01", "host-legal-01", "Windows 10", "1.0.0");
        });
        log.info("模拟 Agent 注册完成：{} 个（tenant={}）", agentTokens.size(), TENANT);
    }

    @Scheduled(fixedRate = 10000L, initialDelay = 6000L)
    public void reportTelemetry() {
        withTenant(() -> {
            // file 通道：文件操作含敏感内容（驱动检测告警 + 扫描 finding）
            ingest(agentTokens.get("agent-fin-01"), "host-fin-01", "张三",
                    "/财务/薪酬.xlsx", "薪酬表 身份证号 110101199003071234 手机号 13800138000");
            ingest(agentTokens.get("agent-rd-02"), "host-rd-02", "王五",
                    "/研发/Main.java", "import com.foo.Bar; public class Main { AKIAIOSFODNN7EXAMPLE }");
            ingest(agentTokens.get("agent-hr-01"), "host-hr-01", "李四",
                    "/HR/员工名单.csv", "员工名单 身份证号 220102199003071234 手机号 13912345678");
            ingest(agentTokens.get("agent-fin-02"), "host-fin-02", "赵六",
                    "/财务/年报.docx", "财务年报 2026 预算 薪酬");
            ingest(agentTokens.get("agent-legal-01"), "host-legal-01", "周七",
                    "/法务/合同.pdf", "合同 财务报表 预算");
            // 其他通道：供通道审计页（ChannelAuditService 读 EventSearchStore）有真数据
            ingestChannel(agentTokens.get("agent-fin-01"), "device", "host-fin-01", "张三",
                    Map.of("title", "USB 拷贝敏感文档", "action", "usb.copy", "risk", "high", "status", "block"));
            ingestChannel(agentTokens.get("agent-fin-01"), "email", "host-fin-01", "张三",
                    Map.of("title", "外发财务报表", "action", "email.send", "risk", "high", "status", "block"));
            ingestChannel(agentTokens.get("agent-rd-02"), "im", "host-rd-02", "王五",
                    Map.of("title", "IM 传输身份证号", "action", "im.file_send", "risk", "high", "status", "alert"));
            ingestChannel(agentTokens.get("agent-rd-02"), "network", "host-rd-02", "王五",
                    Map.of("title", "上传源码至云盘", "action", "network.upload", "risk", "critical", "status", "block"));
            ingestChannel(agentTokens.get("agent-hr-01"), "screen", "host-hr-01", "李四",
                    Map.of("title", "敏感界面截屏", "action", "screen.capture", "risk", "medium", "status", "alert"));
        });
    }

    private void register(String agentId, String host, String platform, String version) {
        try {
            AgentToken token = ingestService.registerAgent(new AgentInfo(agentId, host, platform, version));
            agentTokens.put(agentId, token.token());
        } catch (Exception e) {
            log.warn("模拟 Agent 注册失败 {}: {}", agentId, e.getMessage());
        }
    }

    private void ingest(String token, String host, String user, String filePath, String content) {
        if (token == null) return;
        try {
            Map<String, Object> event = new java.util.HashMap<>();
            event.put("filePath", filePath);
            event.put("content", content);
            event.put("host", host);
            event.put("user", user);
            event.put("action", "write");
            event.put("fileSize", content.length());
            ingestService.ingestBatch(token, new IngestBatchRequest("file", List.of(event)));
        } catch (Exception e) {
            log.debug("模拟上报失败 {}: {}", host, e.getMessage());
        }
    }

    /** 上报非 file 通道遥测（device/email/im/network/screen）供通道审计页。 */
    private void ingestChannel(String token, String channel, String host, String user, Map<String, Object> fields) {
        if (token == null) return;
        try {
            Map<String, Object> event = new java.util.HashMap<>(fields);
            event.put("host", host);
            event.put("user", user);
            ingestService.ingestBatch(token, new IngestBatchRequest(channel, List.of(event)));
        } catch (Exception e) {
            log.debug("模拟通道上报失败 {} {}: {}", channel, host, e.getMessage());
        }
    }

    private void withTenant(Runnable r) {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        try {
            r.run();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
