package com.dlp.flink.io;

import com.dlp.platform.common.model.Policy;
import org.apache.flink.api.common.serialization.DeserializationSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;

/**
 * Kafka policy-updates value 反序列化：byte[]（信封）→ {@link Policy}。
 * 坏消息降级返回 null（不阻塞广播流）。
 */
public class PolicyDeserialization implements DeserializationSchema<Policy> {

    @Override
    public Policy deserialize(byte[] message) {
        if (message == null || message.length == 0) {
            return null;
        }
        try {
            Envelope env = JsonCodecs.readEnvelope(message);
            if (env.payload() == null || env.type() == null) {
                return null;
            }
            return JsonCodecs.treeToValue(env.payload(), Policy.class);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean isEndOfStream(Policy nextElement) {
        return false;
    }

    @Override
    public TypeInformation<Policy> getProducedType() {
        return TypeInformation.of(Policy.class);
    }
}
