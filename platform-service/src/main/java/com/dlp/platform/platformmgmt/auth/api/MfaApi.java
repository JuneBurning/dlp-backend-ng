package com.dlp.platform.platformmgmt.auth.api;

/**
 * MFA 相关 DTO。
 */
public final class MfaApi {

    private MfaApi() {
    }

    /**
     * MFA 校验结果（迁移自旧 platformmgmt.api.AuthResult 语义）。
     * failureCount 仅在失败时反映当前累计失败次数（成功后归零）。
     */
    public record MfaResult(
            String userId,
            boolean success,
            String reason,
            int failureCount
    ) {
    }
}
