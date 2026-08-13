package com.dlp.flink;

import com.dlp.flink.ueba.AnomalyEvent;
import com.dlp.flink.ueba.EntityMetricMean;
import com.dlp.flink.ueba.EntityMetrics;
import com.dlp.flink.ueba.MetricStat;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.BaselineUpdate;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.model.TelemetryEvent;
import com.esotericsoftware.kryo.serializers.JavaSerializer;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;

/**
 * Flink 序列化配置：为 record 类型注册 Kryo {@link JavaSerializer}。
 *
 * <p>背景：Flink 1.18 TypeExtractor 把 Java record 归为 GenericTypeInfo → Kryo，而 Kryo 4 的
 * {@code FieldSerializer} 无法处理 record（final 字段、无 setter、须用规范构造器），导致 keyBy/窗口/汇
 * 跨算子序列化 record（TelemetryEvent/Alert/BaselineUpdate 等）时失败——**生产与测试同路径**。
 *
 * <p>修法：record 加 {@code implements Serializable} + 注册 JavaSerializer（Java 序列化递归支持
 * record/Instant/enum/嵌套 record）。生产作业（{@link env.SecurityStreamEnvironment}）与测试 env 均调用。
 */
public final class FlinkTypeConfig {

    private FlinkTypeConfig() {
    }

    public static void configure(StreamExecutionEnvironment env) {
        var cfg = env.getConfig();
        Class<? extends com.esotericsoftware.kryo.Serializer<?>> js = jsClass();
        cfg.addDefaultKryoSerializer(TelemetryEvent.class, js);
        cfg.addDefaultKryoSerializer(TelemetryEvent.EventSource.class, js);
        cfg.addDefaultKryoSerializer(Alert.class, js);
        cfg.addDefaultKryoSerializer(BaselineUpdate.class, js);
        cfg.addDefaultKryoSerializer(PeerDeviationUpdate.class, js);
        cfg.addDefaultKryoSerializer(EntityRiskScoreUpdate.class, js);
        cfg.addDefaultKryoSerializer(Policy.class, js);
        cfg.addDefaultKryoSerializer(AnomalyEvent.class, js);
        cfg.addDefaultKryoSerializer(EntityMetrics.class, js);
        cfg.addDefaultKryoSerializer(EntityMetricMean.class, js);
        cfg.addDefaultKryoSerializer(MetricStat.class, js);
    }

    /** JavaSerializer 继承 {@code Serializer<Object>}，与 {@code Serializer<?>} 边界严格不兼容，强制转换。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Class<? extends com.esotericsoftware.kryo.Serializer<?>> jsClass() {
        return (Class) (Class<?>) JavaSerializer.class;
    }
}
