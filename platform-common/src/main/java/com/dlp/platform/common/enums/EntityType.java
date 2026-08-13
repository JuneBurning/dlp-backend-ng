package com.dlp.platform.common.enums;

/** 实体类型（图数据库顶点）。 */
public enum EntityType {
    USER("user", "用户"),
    HOST("host", "主机"),
    ASSET("asset", "资产"),
    FILE("file", "文件"),
    APPLICATION("application", "应用");

    private final String code;
    private final String label;

    EntityType(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static EntityType fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("实体类型不能为空");
        }
        for (EntityType t : values()) {
            if (t.code.equalsIgnoreCase(code)) {
                return t;
            }
        }
        throw new IllegalArgumentException("未知的实体类型: " + code);
    }
}
