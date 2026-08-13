package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 策略发布启动器（合并运行时）。
 * 启动时把已启用的 DLP 策略（dlp_policies.status=1）发布到 POLICY_UPDATES topic，
 * 供 flink-jobs 的规则引擎广播态热加载——否则广播态为空，agent 遥测无策略可匹配、产生零告警。
 *
 * 运行时机：ApplicationRunner 在各 @PostConstruct 订阅者就绪后执行，
 * 故发布能被订阅者接收（InMemoryEventBus 同步扇出 + retained 历史）；flink-jobs 经 Kafka 独立消费。
 */
@Component
@Order(0)
@ConditionalOnProperty(name = "dlp.dlp.publish-policies-on-startup", havingValue = "true", matchIfMissing = true)
public class PolicyPublishRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PolicyPublishRunner.class);

    private final DlpPolicyJpaRepository repo;
    private final DlpPolicyService policyService;
    private final EventBus eventBus;

    public PolicyPublishRunner(DlpPolicyJpaRepository repo, DlpPolicyService policyService, EventBus eventBus) {
        this.repo = repo;
        this.policyService = policyService;
        this.eventBus = eventBus;
    }

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        List<DlpPolicyEntity> enabled = repo.findAll().stream()
                .filter(e -> e.getStatus() != null && e.getStatus() == 1)
                .toList();
        int n = 0;
        for (DlpPolicyEntity e : enabled) {
            Policy p = policyService.toBusPolicy(e);
            eventBus.publish(Topics.POLICY_UPDATES, e.getTenantId(), e.getId(), p);
            n++;
        }
        log.info("策略发布启动器：发布 {} 条已启用 DLP 策略到 POLICY_UPDATES（供 flink-jobs 规则引擎匹配）", n);
    }
}
