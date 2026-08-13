package com.dlp.platform.dlp.domain;

import com.dlp.platform.common.enums.AlertStatus;

/**
 * DLP 事件处置动作（Req 4.4/4.5）。映射到告警状态。
 */
public enum HandleAction {

    ACKNOWLEDGE("acknowledge", AlertStatus.INVESTIGATING),
    CLOSE("close", AlertStatus.CLOSED),
    REOPEN("reopen", AlertStatus.NEW);

    private final String code;
    private final AlertStatus toStatus;

    HandleAction(String code, AlertStatus toStatus) {
        this.code = code;
        this.toStatus = toStatus;
    }

    public String getCode() {
        return code;
    }

    public AlertStatus toStatus() {
        return toStatus;
    }

    public static HandleAction fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("处置动作不能为空");
        }
        for (HandleAction a : values()) {
            if (a.code.equalsIgnoreCase(code)) {
                return a;
            }
        }
        throw new IllegalArgumentException("不受支持的处置动作：" + code);
    }
}
