package com.dlp.platform.common.storage.kafka;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.storage.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link KafkaTopicInitializer} 单元测试：验证主题清单构造（静态 5 + 全量通道 raw-events）
 * 与分区/副本配置，且 afterPropertiesSet 关闭时不连 broker、降级路径不抛异常。
 * 不依赖真实 Kafka broker（buildTopics 为纯函数；autoCreate=false 直接短路）。
 */
class KafkaTopicInitializerTest {

    private static KafkaProperties emptyProperties() {
        KafkaProperties props = new KafkaProperties();
        props.setBootstrapServers(List.of("localhost:9092"));
        return props;
    }

    @Test
    void buildTopics_containsAllStaticTopics() {
        KafkaTopicInitializer init = new KafkaTopicInitializer(emptyProperties(), true, 1, 1, Duration.ofSeconds(2));
        Set<String> names = init.buildTopics().stream().map(NewTopic::name).collect(Collectors.toSet());
        assertThat(names).contains(
                Topics.POLICY_UPDATES,
                Topics.ALERT_EVENTS,
                Topics.PLAYBOOK_TRIGGERS,
                Topics.TRUST_EVENTS,
                Topics.EXTERNAL_EVENTS);
    }

    @Test
    void buildTopics_containsRawEventsPerChannel() {
        KafkaTopicInitializer init = new KafkaTopicInitializer(emptyProperties(), true, 1, 1, Duration.ofSeconds(2));
        Set<String> names = init.buildTopics().stream().map(NewTopic::name).collect(Collectors.toSet());
        for (Channel ch : Channel.values()) {
            assertThat(names).contains(Topics.rawEvents(ch.getCode()));
        }
    }

    @Test
    void buildTopics_appliesPartitionAndReplicationFactor() {
        KafkaTopicInitializer init = new KafkaTopicInitializer(emptyProperties(), true, 3, 2, Duration.ofSeconds(2));
        List<NewTopic> topics = init.buildTopics();
        assertThat(topics).isNotEmpty();
        for (NewTopic t : topics) {
            assertThat(t.numPartitions()).isEqualTo(3);
            assertThat(t.replicationFactor()).isEqualTo((short) 2);
        }
    }

    @Test
    void buildTopics_totalCountIsStaticPlusChannels() {
        KafkaTopicInitializer init = new KafkaTopicInitializer(emptyProperties(), true, 1, 1, Duration.ofSeconds(2));
        int expected = KafkaTopicInitializer.staticTopicNames().size() + Channel.values().length;
        assertThat(init.buildTopics()).hasSize(expected);
    }

    @Test
    void afterPropertiesSet_disabledShortCircuitsWithoutBroker() {
        // autoCreate=false：应直接短路返回，绝不连 broker，不抛异常
        KafkaTopicInitializer init = new KafkaTopicInitializer(emptyProperties(), false, 1, 1, Duration.ofSeconds(2));
        // 不连 broker 即不应抛异常
        init.afterPropertiesSet();
    }

    @Test
    void afterPropertiesSet_unreachableBrokerDegradesGracefully() {
        // 指向不存在的 broker，2s 超时后必须降级返回，绝不向上抛
        KafkaProperties props = new KafkaProperties();
        props.setBootstrapServers(List.of("localhost:59999"));
        KafkaTopicInitializer init = new KafkaTopicInitializer(props, true, 1, 1, Duration.ofSeconds(2));
        init.afterPropertiesSet();
    }
}
