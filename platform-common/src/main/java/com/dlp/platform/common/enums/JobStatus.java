package com.dlp.platform.common.enums;

/**
 * SOAR 任务/Playbook_Run 状态。
 * 最终态集合 ∈ {completed, failed, compensated}（Req 8.8）。
 */
public enum JobStatus {
    PENDING("pending", "等待"),
    RUNNING("running", "运行中"),
    COMPLETED("completed", "已完成"),
    FAILED("failed", "已失败"),
    COMPENSATED("compensated", "已补偿");

    private final String code;
    private final String label;

    JobStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 是否为终态（Req 8.8）。 */
    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == COMPENSATED;
    }

    public static JobStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("任务状态不能为空");
        }
        for (JobStatus s : values()) {
            if (s.code.equalsIgnoreCase(code)) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知的任务状态: " + code);
    }
}
