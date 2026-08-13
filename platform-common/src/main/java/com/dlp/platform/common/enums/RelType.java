package com.dlp.platform.common.enums;

/** 关系类型（图数据库边），derive 表示数据血缘。 */
public enum RelType {
    ACCESS("access", "访问"),
    TRANSFER("transfer", "传输"),
    COMMUNICATE("communicate", "通信"),
    DERIVE("derive", "血缘");

    private final String code;
    private final String label;

    RelType(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static RelType fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("关系类型不能为空");
        }
        for (RelType r : values()) {
            if (r.code.equalsIgnoreCase(code)) {
                return r;
            }
        }
        throw new IllegalArgumentException("未知的关系类型: " + code);
    }
}
