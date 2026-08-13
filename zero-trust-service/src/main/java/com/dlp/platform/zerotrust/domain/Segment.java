package com.dlp.platform.zerotrust.domain;

/** 微隔离网段（Req 7.5）。 */
public record Segment(String segmentId, String tenantId, String name, String cidr) {
}
