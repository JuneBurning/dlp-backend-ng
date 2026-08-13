package com.dlp.platform.dlp.dlpapi.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * JSON 列编解码工具（dlp-center JPA 实体的 TEXT/JSON 列读写）。
 * 复用平台 ObjectMapper。H2 PG 模式不支持 JSONB 操作符，故 JSON 列统一以 TEXT 存、解析在应用层。
 */
@Component
public class JsonSupport {

    private final ObjectMapper mapper;

    public JsonSupport(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** 将任意对象序列化为 JSON 字符串（null 安全）。 */
    public String toJson(Object o) {
        if (o == null) return null;
        try {
            return mapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    /** 将 JSON 字符串解析为 Object（保留 Map/List 结构，null 安全）。 */
    public Object parse(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return mapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return json;
        }
    }

    /** 将 JSON 字符串解析为字符串列表。 */
    public List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return mapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    /** 将 JSON 字符串解析为 Map。 */
    public Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
