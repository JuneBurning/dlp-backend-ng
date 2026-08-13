package com.dlp.platform.ingest.registry;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.ingest.config.IngestProperties;
import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.common.exception.AuthException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版 Agent 注册表。默认兜底实现（无 JPA/H2 环境与测试用）。
 * dlp-center 合并运行时时 JpaAgentRegistry（@Primary）覆盖；本类作 fallback。
 */
@Component
public class InMemoryAgentRegistry implements AgentRegistry {

    private final long tokenLifetimeSeconds;
    private final Map<String, AgentRecord> byAgentId = new ConcurrentHashMap<>();
    private final Map<String, String> tokenToAgentId = new ConcurrentHashMap<>();

    public InMemoryAgentRegistry(IngestProperties props) {
        this.tokenLifetimeSeconds = props.agentTokenLifetimeSeconds();
    }

    @Override
    public AgentToken register(String tenantId, AgentInfo info) {
        requireNonBlank(info.agentId(), "agentId");
        requireNonBlank(info.host(), "host");
        requireNonBlank(info.platform(), "platform");
        requireNonBlank(info.version(), "version");

        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plusSeconds(tokenLifetimeSeconds);
        AgentToken agentToken = new AgentToken(token, info.agentId(), tenantId, expiresAt);

        AgentRecord existing = byAgentId.get(info.agentId());
        int configVersion = existing == null ? 1 : existing.configVersion;
        Map<String, Object> config = existing == null ? new HashMap<>() : new HashMap<>(existing.config);
        List<String> policyRefs = existing == null ? List.of() : List.copyOf(existing.policyRefs);

        AgentRecord record = new AgentRecord(info, tenantId, agentToken, configVersion, config, policyRefs);
        byAgentId.put(info.agentId(), record);
        tokenToAgentId.put(token, info.agentId());
        return agentToken;
    }

    @Override
    public AgentToken authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new AuthException("Agent 令牌缺失");
        }
        String agentId = tokenToAgentId.get(token);
        if (agentId == null) {
            throw new AuthException("Agent 令牌无效");
        }
        AgentRecord record = byAgentId.get(agentId);
        if (record == null || record.token.isExpired()) {
            tokenToAgentId.remove(token);
            throw new AuthException("Agent 令牌已过期或失效");
        }
        return record.token;
    }

    @Override
    public AgentConfig heartbeat(String agentId) {
        AgentRecord record = byAgentId.get(agentId);
        if (record == null) {
            throw new NotFoundException("Agent 不存在：" + agentId);
        }
        return new AgentConfig(record.configVersion, record.config, record.policyRefs);
    }

    @Override
    public List<AgentSummary> list(String tenantId) {
        List<AgentSummary> out = new ArrayList<>();
        for (AgentRecord r : byAgentId.values()) {
            if (tenantId == null || tenantId.equals(r.tenantId)) {
                out.add(new AgentSummary(r.info.agentId(), r.tenantId, r.info.host(),
                        r.info.platform(), r.info.version(), "online",
                        r.configVersion, r.token.expiresAt(), r.token.expiresAt()));
            }
        }
        return out;
    }

    @Override
    public Optional<AgentSummary> findById(String agentId) {
        AgentRecord r = byAgentId.get(agentId);
        return r == null ? Optional.empty()
                : Optional.of(new AgentSummary(r.info.agentId(), r.tenantId, r.info.host(),
                        r.info.platform(), r.info.version(), "online",
                        r.configVersion, r.token.expiresAt(), r.token.expiresAt()));
    }

    /** 供测试/管理：更新某 Agent 的采集/策略配置并自增版本号（模拟策略热更新下发）。 */
    public AgentConfig updateConfig(String agentId, Map<String, Object> collectionConfig, List<String> policyRefs) {
        AgentRecord record = byAgentId.get(agentId);
        if (record == null) {
            throw new NotFoundException("Agent 不存在：" + agentId);
        }
        int newVersion = record.configVersion + 1;
        AgentRecord updated = new AgentRecord(record.info, record.tenantId, record.token,
                newVersion, Map.copyOf(collectionConfig), List.copyOf(policyRefs));
        byAgentId.put(agentId, updated);
        return new AgentConfig(newVersion, collectionConfig, policyRefs);
    }

    private void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "缺失必填元数据字段：" + field);
        }
    }

    public void clear() {
        byAgentId.clear();
        tokenToAgentId.clear();
    }

    private static final class AgentRecord {
        final AgentInfo info;
        final String tenantId;
        final AgentToken token;
        final int configVersion;
        final Map<String, Object> config;
        final List<String> policyRefs;

        AgentRecord(AgentInfo info, String tenantId, AgentToken token, int configVersion,
                    Map<String, Object> config, List<String> policyRefs) {
            this.info = info;
            this.tenantId = tenantId;
            this.token = token;
            this.configVersion = configVersion;
            this.config = config;
            this.policyRefs = policyRefs;
        }
    }
}
