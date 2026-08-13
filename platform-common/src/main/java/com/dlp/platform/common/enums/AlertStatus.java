package com.dlp.platform.common.enums;

/** 告警状态。 */
public enum AlertStatus {
    NEW("new", "新建"),
    INVESTIGATING("investigating", "调查中"),
    CLOSED("closed", "已关闭");

    private final String code;
    private final String label;

    AlertStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static AlertStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("告警状态不能为空");
        }
        for (AlertStatus s : values()) {
            if (s.code.equalsIgnoreCase(code)) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知的告警状态: " + code);
    }
}
