package com.dlp.platform.soar.service;

/** 动作执行失败（触发重试/补偿，Req 8.9/8.10）。 */
public class ActionFailedException extends RuntimeException {

    private final String actionId;
    private final int attempt;

    public ActionFailedException(String actionId, int attempt, String reason) {
        super("动作执行失败 actionId=" + actionId + " attempt=" + attempt + " reason=" + reason);
        this.actionId = actionId;
        this.attempt = attempt;
    }

    public String actionId() {
        return actionId;
    }

    public int attempt() {
        return attempt;
    }
}
