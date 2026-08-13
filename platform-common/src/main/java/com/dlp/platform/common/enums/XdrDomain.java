package com.dlp.platform.common.enums;

/** XDR 域（Req 5.1）。 */
public enum XdrDomain {
    CLOUD("cloud", "云"),
    ENDPOINT("endpoint", "终端"),
    NETWORK("network", "网络");

    private final String code;
    private final String label;

    XdrDomain(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static XdrDomain fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("XDR 域不能为空");
        }
        for (XdrDomain d : values()) {
            if (d.code.equalsIgnoreCase(code)) {
                return d;
            }
        }
        throw new IllegalArgumentException("未知的 XDR 域: " + code);
    }
}
