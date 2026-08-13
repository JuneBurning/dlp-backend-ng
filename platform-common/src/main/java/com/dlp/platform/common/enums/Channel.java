package com.dlp.platform.common.enums;

/**
 * 遥测/审计通道。六大审计通道为前六个值（device~screen），cloud 与 ai 为额外通道。
 * 对应设计文档 §Data Models TelemetryEvent.channel。
 */
public enum Channel {
    DEVICE("device", "设备"),
    EMAIL("email", "邮件"),
    FILE("file", "文件"),
    IM("im", "IM"),
    NETWORK("network", "网络"),
    SCREEN("screen", "屏幕"),
    CLOUD("cloud", "云"),
    AI("ai", "AI");

    private final String code;
    private final String label;

    Channel(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 大小写不敏感解析；无法匹配时抛 IllegalArgumentException。 */
    public static Channel fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("通道不能为空");
        }
        for (Channel c : values()) {
            if (c.code.equalsIgnoreCase(code)) {
                return c;
            }
        }
        throw new IllegalArgumentException("未知的通道: " + code);
    }

    /** 是否为六大审计通道之一。 */
    public boolean isAuditChannel() {
        switch (this) {
            case DEVICE, EMAIL, FILE, IM, NETWORK, SCREEN -> {
                return true;
            }
            default -> {
                return false;
            }
        }
    }
}
