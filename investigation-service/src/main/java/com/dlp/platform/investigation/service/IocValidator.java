package com.dlp.platform.investigation.service;

import com.dlp.platform.common.enums.IocType;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * IOC 格式校验器（Req 9.4/9.5）：IP、域名、URL、文件哈希、邮箱地址。
 */
@Component
public class IocValidator {

    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern DOMAIN = Pattern.compile(
            "^(?=.{1,253}$)([a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$");
    private static final Pattern URL = Pattern.compile("^https?://[\\w\\-.]+(:\\d+)?(/\\S*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HASH = Pattern.compile("^[a-fA-F0-9]{32}$|^[a-fA-F0-9]{40}$|^[a-fA-F0-9]{64}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /**
     * 校验 IOC 类型与值。类型为空/不支持或格式不符返回 false（Req 9.5）。
     */
    public boolean isValid(IocType type, String value) {
        if (type == null || value == null || value.isBlank()) {
            return false;
        }
        return switch (type) {
            case IP -> IPV4.matcher(value).matches();
            case DOMAIN -> DOMAIN.matcher(value).matches();
            case URL -> URL.matcher(value).matches();
            case FILE_HASH -> HASH.matcher(value).matches();
            case EMAIL -> EMAIL.matcher(value).matches();
        };
    }
}
