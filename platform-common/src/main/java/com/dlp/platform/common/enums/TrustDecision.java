package com.dlp.platform.common.enums;

/** 零信任持续信任评估决策（Req 7.1）。 */
public enum TrustDecision {
    ALLOW("allow", "放行"),
    DENY("deny", "拒绝"),
    MFA("mfa", "二次验证");

    private final String code;
    private final String label;

    TrustDecision(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static TrustDecision fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("信任决策不能为空");
        }
        for (TrustDecision d : values()) {
            if (d.code.equalsIgnoreCase(code)) {
                return d;
            }
        }
        throw new IllegalArgumentException("未知的信任决策: " + code);
    }
}
