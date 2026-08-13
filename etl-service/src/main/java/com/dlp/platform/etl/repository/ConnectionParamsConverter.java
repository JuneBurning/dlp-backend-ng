package com.dlp.platform.etl.repository;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * connection_params（{@code Map<String,String>}）↔ JSON 文本列 的 JPA 转换器。
 * 使用行式 {@code key=urlenc(value)} 编码，避免在 store/entity 引入 ObjectMapper 依赖
 * （使 @DataJpaTest 切片上下文无需额外 Jackson 配置即可装配）。
 */
@Converter
public class ConnectionParamsConverter implements AttributeConverter<Map<String, String>, String> {

    @Override
    public String convertToDatabaseColumn(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        return sb.toString();
    }

    @Override
    public Map<String, String> convertToEntityAttribute(String dbData) {
        Map<String, String> map = new LinkedHashMap<>();
        if (dbData == null || dbData.isBlank()) {
            return map;
        }
        for (String line : dbData.split("\n")) {
            int idx = line.indexOf('=');
            if (idx <= 0) {
                continue;
            }
            map.put(dec(line.substring(0, idx)), dec(line.substring(idx + 1)));
        }
        return map;
    }

    private static String enc(String s) {
        if (s == null) {
            return "";
        }
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String dec(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return s;
        }
    }
}
