package com.dlp.platform.policy.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.policy.api.CreatePolicyRequest;
import com.dlp.platform.policy.api.PublishAck;
import com.dlp.platform.policy.api.SimulateRequest;
import com.dlp.platform.policy.config.PolicyProperties;
import com.dlp.platform.policy.domain.SimulationHit;
import com.dlp.platform.policy.domain.SimulationResult;
import com.dlp.platform.policy.repository.JpaPolicyStore;
import com.dlp.platform.policy.repository.PolicyStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 策略服务。策略创建/校验、模拟、发布与状态机（Req 2.1–2.7）。
 * 发布时将策略变更写入 policy-updates 事件总线，供流处理引擎热加载（Req 2.4/2.6）。
 */
@Service
public class PolicyService {

    private static final Logger log = LoggerFactory.getLogger(PolicyService.class);

    /** 策略更新事件总线 Topic（流处理引擎订阅以热加载已发布策略版本）。 */
    public static final String POLICY_UPDATES_TOPIC = "policy-updates";

    private final PolicyStore store;
    private final EventBus eventBus;
    private final ObjectMapper objectMapper;
    private final TenantGuard tenantGuard;
    private final PolicyProperties props;
    private final PolicyRuleMatcher matcher;

    public PolicyService(PolicyStore store, EventBus eventBus, ObjectMapper objectMapper,
                         TenantGuard tenantGuard, PolicyProperties props, PolicyRuleMatcher matcher) {
        this.store = store;
        this.eventBus = eventBus;
        this.objectMapper = objectMapper;
        this.tenantGuard = tenantGuard;
        this.props = props;
        this.matcher = matcher;
    }

    /**
     * 创建策略（Req 2.1/2.2/2.7）：结构/字段校验 + ≤1MB 校验 → 持久化为 draft（version=1）。
     */
    @Transactional
    public Policy createPolicy(CreatePolicyRequest request) {
        String tenantId = tenantGuard.currentTenantId();
        Channel channel = Channel.fromCode(request.channel());

        String ruleSpec = request.ruleSpec();
        int size = ruleSpec.getBytes(StandardCharsets.UTF_8).length;
        if (size > props.maxRuleSpecBytes()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "ruleSpec 超过大小上限：" + size + " > " + props.maxRuleSpecBytes() + " 字节");
        }
        validateJsonStructure(ruleSpec);

        Policy policy = new Policy(JpaPolicyStore.newPolicyId(), tenantId, channel, ruleSpec, 1, PolicyStatus.DRAFT);
        Policy saved = store.save(policy);
        log.info("创建策略 tenantId={} policyId={} channel={}", tenantId, saved.policyId(), channel.getCode());
        return saved;
    }

    /**
     * 模拟测试（Req 2.3）：回放 ≤10000 条样本事件，返回逐条命中结果。
     */
    public SimulationResult simulate(String policyId, SimulateRequest request) {
        String tenantId = tenantGuard.currentTenantId();
        Policy policy = requirePolicy(tenantId, policyId);

        int sampleCount = request.events().size();
        if (sampleCount > props.maxSampleEvents()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "样本事件数超过上限：" + sampleCount + " > " + props.maxSampleEvents());
        }

        List<SimulationHit> hits = new ArrayList<>(sampleCount);
        int hitCount = 0;
        List<Map<String, Object>> events = request.events();
        for (int i = 0; i < events.size(); i++) {
            Map<String, Object> event = events.get(i);
            boolean hit = matcher.matches(policy.ruleSpec(), event);
            if (hit) {
                hitCount++;
            }
            String eventId = stringOr(event.get("eventId"), "evt-" + i);
            hits.add(new SimulationHit(eventId, i, hit));
        }
        return new SimulationResult(policyId, policy.version(), sampleCount, hitCount, hits);
    }

    /**
     * 发布策略（Req 2.4/2.5/2.7）：draft/published 可发布（重发布自增版本号）；disabled 拒绝。
     * 发布后将策略变更写入 policy-updates Topic（流处理引擎 30s 内收敛采用，Req 2.6）。
     */
    @Transactional
    public PublishAck publishPolicy(String policyId) {
        String tenantId = tenantGuard.currentTenantId();
        Policy policy = requirePolicy(tenantId, policyId);

        if (policy.status() == PolicyStatus.DISABLED) {
            throw new BusinessRuleException(ErrorCode.STATE_TRANSITION_ILLEGAL,
                    "处于 disabled 状态的策略不可发布");
        }

        int newVersion = policy.status() == PolicyStatus.PUBLISHED ? policy.nextVersion() : policy.version();
        Policy published = new Policy(policyId, tenantId, policy.channel(), policy.ruleSpec(),
                newVersion, PolicyStatus.PUBLISHED);
        store.save(published);

        // 发布到策略更新通道（流处理引擎热加载）
        eventBus.publish(POLICY_UPDATES_TOPIC, tenantId, tenantId, published);

        log.info("发布策略 tenantId={} policyId={} version={}", tenantId, policyId, newVersion);
        return new PublishAck(policyId, newVersion, PolicyStatus.PUBLISHED.getCode(), Instant.now());
    }

    /** 查询策略（供模拟/发布前校验与前端展示）。 */
    public Policy getPolicy(String policyId) {
        return requirePolicy(tenantGuard.currentTenantId(), policyId);
    }

    private Policy requirePolicy(String tenantId, String policyId) {
        return store.findById(tenantId, policyId)
                .orElseThrow(() -> new NotFoundException("策略不存在：" + policyId));
    }

    private void validateJsonStructure(String ruleSpec) {
        try {
            // 必须为合法 JSON 对象
            var node = objectMapper.readTree(ruleSpec);
            if (!node.isObject()) {
                throw new ValidationException(ErrorCode.VALIDATION_FAILED, "ruleSpec 必须是 JSON 对象");
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException(ErrorCode.VALIDATION_FAILED, "ruleSpec 不是合法 JSON：" + e.getMessage());
        }
    }

    private static String stringOr(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }
}
