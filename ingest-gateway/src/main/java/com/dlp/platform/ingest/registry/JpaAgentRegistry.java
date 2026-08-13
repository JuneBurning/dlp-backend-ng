package com.dlp.platform.ingest.registry;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.AuthException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.ingest.config.IngestProperties;
import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.domain.AgentToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * JPA 持久化 Agent 注册表（@Primary，覆盖 InMemoryAgentRegistry）。
 * Agent 元数据 + 令牌哈希持久化到 H2/PG（ingest_agents 表）。
 * 令牌原文只在注册时返回一次；DB 存 SHA-256 哈希（仿 platform_refresh_tokens）。
 */
@Component
@Primary
public class JpaAgentRegistry implements AgentRegistry {

    private final AgentJpaRepository repo;
    private final ObjectMapper objectMapper;
    private final long tokenLifetimeSeconds;

    public JpaAgentRegistry(AgentJpaRepository repo, ObjectMapper objectMapper, IngestProperties props) {
        this.repo = repo;
        this.objectMapper = objectMapper;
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
        Instant now = Instant.now();

        // 重复注册：更新元数据 + 换新令牌，保留配置版本/采集配置
        AgentEntity e = repo.findByAgentId(info.agentId()).orElseGet(AgentEntity::new);
        boolean fresh = e.getId() == null;
        if (fresh) {
            e.setId(UUID.randomUUID().toString());
            e.setTenantId(tenantId);
            e.setAgentId(info.agentId());
            e.setConfigVersion(1);
            e.setConfig(toJson(Map.of()));
            e.setPolicyRefs(toJson(List.of()));
            e.setEnrolledAt(now);
        }
        e.setHost(info.host());
        e.setPlatform(info.platform());
        e.setVersion(info.version());
        e.setTokenHash(sha256(token));
        e.setTokenExpiresAt(expiresAt);
        e.setStatus("online");
        e.setLastSeen(now);
        repo.save(e);
        return new AgentToken(token, info.agentId(), tenantId, expiresAt);
    }

    @Override
    public AgentToken authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new AuthException("Agent 令牌缺失");
        }
        AgentEntity e = repo.findByTokenHash(sha256(token))
                .orElseThrow(() -> new AuthException("Agent 令牌无效"));
        if (e.getTokenExpiresAt() != null && Instant.now().isAfter(e.getTokenExpiresAt())) {
            throw new AuthException("Agent 令牌已过期");
        }
        e.setLastSeen(Instant.now());
        e.setStatus("online");
        repo.save(e);
        return new AgentToken(token, e.getAgentId(), e.getTenantId(), e.getTokenExpiresAt());
    }

    @Override
    public AgentConfig heartbeat(String agentId) {
        AgentEntity e = repo.findByAgentId(agentId)
                .orElseThrow(() -> new NotFoundException("Agent 不存在：" + agentId));
        e.setLastSeen(Instant.now());
        e.setStatus("online");
        repo.save(e);
        return new AgentConfig(e.getConfigVersion() == null ? 1 : e.getConfigVersion(),
                parseMap(e.getConfig()), parseList(e.getPolicyRefs()));
    }

    @Override
    public List<AgentSummary> list(String tenantId) {
        return repo.findByTenantId(tenantId).stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public Optional<AgentSummary> findById(String agentId) {
        return repo.findByAgentId(agentId).map(this::toSummary);
    }

    private AgentSummary toSummary(AgentEntity e) {
        return new AgentSummary(e.getAgentId(), e.getTenantId(), e.getHost(),
                e.getPlatform(), e.getVersion(), e.getStatus(),
                e.getConfigVersion() == null ? 1 : e.getConfigVersion(),
                e.getEnrolledAt(), e.getLastSeen());
    }

    private void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "缺失必填元数据字段：" + field);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String sha256(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(h.length * 2);
            for (byte b : h) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
