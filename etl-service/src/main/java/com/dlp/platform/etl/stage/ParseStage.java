package com.dlp.platform.etl.stage;

import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 解析 stage：原始报文 → 打平字段 Map（写入 {@code ctx.parsed}）。
 * 探测格式：JSON（优先） / key=value 对 / CEF / syslog regex（v1 实现 JSON + key=value + CEF，其余回落原始串）。
 * 借鉴 secbrain data-etl {@code SecLogParsePipeline} 的"打平单条数据"职责，去掉 FastJSON 依赖改用 Jackson。
 */
@Component
public class ParseStage extends PipelineBase<EtlContext> {

    private static final Logger log = LoggerFactory.getLogger(ParseStage.class);

    private final ObjectMapper mapper;

    public ParseStage(ObjectMapper mapper) {
        super("parseStage");
        this.mapper = mapper;
    }

    @Override
    public void process(EtlContext ctx) {
        long start = System.currentTimeMillis();
        String raw = ctx.getRawInput();
        try {
            Map<String, Object> parsed;
            String trimmed = raw == null ? "" : raw.trim();
            if (trimmed.isEmpty()) {
                parsed = new HashMap<>();
            } else if (trimmed.startsWith("{")) {
                parsed = parseJson(trimmed);
            } else if (trimmed.startsWith("CEF:")) {
                parsed = parseCef(trimmed);
            } else if (isKeyValuePairs(trimmed)) {
                parsed = parseKeyValue(trimmed);
            } else {
                // 无法结构化：保留原文以便下游 normalize 兜底
                parsed = new HashMap<>();
                parsed.put("raw", trimmed);
            }
            ctx.setParsed(parsed);
        } catch (Exception e) {
            log.warn("[parseStage] 解析失败 trace={} src={}: {}", ctx.getTraceId(), ctx.getSourceType(), e.getMessage());
            Map<String, Object> fallback = new HashMap<>();
            fallback.put("raw", raw);
            ctx.setParsed(fallback);
        }
        forward(ctx);
        logCostTime(name, start);
    }

    private Map<String, Object> parseJson(String json) throws Exception {
        JsonNode node = mapper.readTree(json);
        Map<String, Object> map = new HashMap<>();
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                map.put(e.getKey(), jsonNodeValue(e.getValue()));
            }
        }
        return map;
    }

    private Object jsonNodeValue(JsonNode node) {
        if (node.isObject() || node.isArray()) {
            return node.toString();
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        return node.asText();
    }

    /** 简易 key=value 对（空格分隔），如 syslog 字段串。 */
    private boolean isKeyValuePairs(String s) {
        return s.contains("=") && !s.startsWith("{");
    }

    private Map<String, Object> parseKeyValue(String s) {
        Map<String, Object> map = new HashMap<>();
        for (String pair : s.split("\\s+")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = pair.substring(0, idx);
                String v = pair.substring(idx + 1).replaceAll("^\"|\"$", "");
                map.put(k, v);
            }
        }
        return map;
    }

    /** CEF:Version|Vendor|Product|DevVersion|SignatureID|Name|Severity|Extension，Extension 为 key=value。 */
    private Map<String, Object> parseCef(String s) {
        Map<String, Object> map = new HashMap<>();
        String body = s.substring("CEF:".length());
        String[] parts = body.split("\\|", 8);
        if (parts.length >= 8) {
            map.put("cef_vendor", parts[1].trim());
            map.put("cef_product", parts[2].trim());
            map.put("cef_signature_id", parts[4].trim());
            map.put("cef_name", parts[5].trim());
            map.put("cef_severity", parts[6].trim());
            for (String pair : parts[7].trim().split("\\s+")) {
                int idx = pair.indexOf('=');
                if (idx > 0) {
                    map.put(pair.substring(0, idx), pair.substring(idx + 1).replaceAll("^\"|\"$", ""));
                }
            }
        }
        return map;
    }

}
