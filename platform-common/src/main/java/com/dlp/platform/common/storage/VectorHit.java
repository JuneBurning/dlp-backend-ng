package com.dlp.platform.common.storage;

import java.util.Map;

/**
 * 向量命中（语义检索结果，Req 10.5）。
 */
public record VectorHit(String id, double similarity, Map<String, Object> metadata) {
}
