package com.dlp.platform.common.enums;

/** IOC 类型（Req 9.4）：IP 地址、域名、URL、文件哈希、邮箱地址。 */
public enum IocType {
    IP("ip", "IP 地址"),
    DOMAIN("domain", "域名"),
    URL("url", "URL"),
    FILE_HASH("file_hash", "文件哈希"),
    EMAIL("email", "邮箱地址");

    private final String code;
    private final String label;

    IocType(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static IocType fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("IOC 类型不能为空");
        }
        for (IocType t : values()) {
            if (t.code.equalsIgnoreCase(code)) {
                return t;
            }
        }
        throw new IllegalArgumentException("未知的 IOC 类型: " + code);
    }
}
