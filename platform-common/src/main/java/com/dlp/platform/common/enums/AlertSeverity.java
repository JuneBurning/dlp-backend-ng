package com.dlp.platform.common.enums;

/** 告警严重程度。 */
public enum AlertSeverity {
    LOW("low", "低"),
    MEDIUM("medium", "中"),
    HIGH("high", "高"),
    CRITICAL("critical", "严重");

    private final String code;
    private final String label;

    AlertSeverity(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static AlertSeverity fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("严重程度不能为空");
        }
        for (AlertSeverity s : values()) {
            if (s.code.equalsIgnoreCase(code)) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知的严重程度: " + code);
    }
}
