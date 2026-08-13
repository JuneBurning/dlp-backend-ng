package com.dlp.flink.util;

import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 布隆过滤器助手（移植自 secbrain {@code BloomFilterHelper}）。
 *
 * <p>从 classpath 加载 Guava {@link BloomFilter}（.bf 资源）用于 IOC IP 预筛。
 * 资源缺失时返回空实例（{@link #mightContain} 恒为 false），调用方据此跳过预筛、走全量查询。
 */
public final class BloomFilterHelper {

    private static final Logger log = LoggerFactory.getLogger(BloomFilterHelper.class);
    private static final ConcurrentHashMap<String, BloomFilterHelper> CACHE = new ConcurrentHashMap<>();

    private final BloomFilter<CharSequence> bloomFilter;
    private final boolean present;

    private BloomFilterHelper(String fileName) {
        BloomFilter<CharSequence> bf = null;
        boolean ok = false;
        try (InputStream in = BloomFilterHelper.class.getClassLoader().getResourceAsStream(fileName)) {
            if (in != null) {
                bf = BloomFilter.readFrom(in, Funnels.stringFunnel(StandardCharsets.UTF_8));
                ok = true;
            }
        } catch (IOException e) {
            log.warn("布隆过滤器资源 {} 加载失败: {}", fileName, e.getMessage());
        }
        this.bloomFilter = bf;
        this.present = ok;
    }

    public static BloomFilterHelper getInstance(String fileName) {
        return CACHE.computeIfAbsent(fileName, BloomFilterHelper::new);
    }

    public boolean mightContain(String value) {
        if (!present || bloomFilter == null || value == null) {
            return false;
        }
        return bloomFilter.mightContain(value);
    }

    public boolean isPresent() {
        return present;
    }
}
