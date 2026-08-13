package com.dlp.platform.common.enums;

/** 租户隔离模式（Req 13.4 / 设计文档 §6.4）。 */
public enum IsolationMode {
    LOGICAL("logical", "逻辑隔离"),
    PHYSICAL("physical", "物理隔离");

    private final String code;
    private final String label;

    IsolationMode(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static IsolationMode fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("隔离模式不能为空");
        }
        for (IsolationMode m : values()) {
            if (m.code.equalsIgnoreCase(code)) {
                return m;
            }
        }
        throw new IllegalArgumentException("未知的隔离模式: " + code);
    }
}
