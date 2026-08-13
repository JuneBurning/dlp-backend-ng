package com.dlp.platform.etl.source;

import com.dlp.platform.etl.repository.SourceConfigStore.SourceConfig;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 文件源轮询器（v1 stub）。v2 TODO：按 {@code connectionParams.path} 读新增行。
 */
@Component
public class FilePoller implements Poller {

    @Override
    public boolean supports(String sourceType) {
        return "FILE".equalsIgnoreCase(sourceType);
    }

    @Override
    public List<String> poll(SourceConfig config) {
        // TODO v2：读 connectionParams.get("path") 文件新增行
        return List.of();
    }
}
