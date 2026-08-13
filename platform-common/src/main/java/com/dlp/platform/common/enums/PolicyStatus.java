package com.dlp.platform.common.enums;

/**
 * 策略状态机：draft → published（可重复发布产生新版本）；published → disabled；disabled 不可发布。
 * 对应 Requirement 2.5 / 2.7。
 */
public enum PolicyStatus {
    DRAFT("draft", "草稿"),
    PUBLISHED("published", "已发布"),
    DISABLED("disabled", "已禁用");

    private final String code;
    private final String label;

    PolicyStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** draft/published 可发布；disabled 不可发布（Req 2.5）。 */
    public boolean canPublish() {
        return this == DRAFT || this == PUBLISHED;
    }

    public static PolicyStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("策略状态不能为空");
        }
        for (PolicyStatus s : values()) {
            if (s.code.equalsIgnoreCase(code)) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知的策略状态: " + code);
    }
}
