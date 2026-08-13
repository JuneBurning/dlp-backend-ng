package com.dlp.flink.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 模式配置解析工具（移植自 secbrain {@code PatternConfigUtils}）。
 *
 * <p>解析源码风格的黑白名单 JSON（{@code {"unitType": [v1, v2]}}）与阈值 JSON（{@code {"unitType": n}}）。
 * 用 Jackson（源码用 fastjson2）；输入输出语义一致。
 */
public final class PatternConfigUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PatternConfigUtils() {
    }

    /** {@code {"k": [v,...]}}（值为字符串）→ Map。 */
    public static Map<String, Set<String>> parseConfig2List(String json) {
        try {
            Map<String, Set<String>> raw = MAPPER.readValue(json, new TypeReference<>() {
            });
            Map<String, Set<String>> out = new HashMap<>();
            for (Map.Entry<String, Set<String>> e : raw.entrySet()) {
                out.put(e.getKey(), e.getValue() == null ? new HashSet<>() : new HashSet<>(e.getValue()));
            }
            return out;
        } catch (Exception e) {
            throw new IllegalArgumentException("解析 list 配置失败: " + e.getMessage(), e);
        }
    }

    /** {@code {"k": n}} → Map。 */
    public static Map<String, Integer> parseConfig2Value(String json) {
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalArgumentException("解析 value 配置失败: " + e.getMessage(), e);
        }
    }

    /** 字符串集合 → 整数集合（端口等）。 */
    public static Map<String, Set<Integer>> strSet2IntSet(Map<String, Set<String>> in) {
        Map<String, Set<Integer>> out = new HashMap<>();
        for (Map.Entry<String, Set<String>> e : in.entrySet()) {
            Set<Integer> ints = new HashSet<>();
            for (String s : e.getValue()) {
                try {
                    ints.add(Integer.parseInt(s));
                } catch (NumberFormatException ignored) {
                    // 跳过非整数
                }
            }
            out.put(e.getKey(), ints);
        }
        return out;
    }
}
