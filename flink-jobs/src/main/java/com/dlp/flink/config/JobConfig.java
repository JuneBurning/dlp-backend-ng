package com.dlp.flink.config;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.storage.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 作业配置（从 classpath {@code flink-jobs.properties} 加载，环境变量覆盖）。
 *
 * <p>所有可配项均带默认值，确保无配置文件时亦能以 sane 默认运行。
 * 部署期通过挂载 ConfigMap 覆盖 {@code flink-jobs.properties} 或注入环境变量（DLP_ 前缀）。
 */
public final class JobConfig {

    private static final Logger log = LoggerFactory.getLogger(JobConfig.class);

    private final String bootstrap;
    private final String groupId;
    private final List<String> rawTopics;
    private final int windowMinutes;
    private final int bruteForceMinCount;
    private final Set<Integer> bruteForcePortBlacklist;
    private final int ddosMinCount;
    private final Set<Integer> ddosPortWhitelist;
    private final int portScanMinCount;
    private final Set<String> portScanIpWhitelist;
    private final String iocSource;
    private final String bloomFilterResource;
    private final int iocCacheMaxSize;
    private final double uebaAnomalyZThreshold;
    private final long uebaRiskHalfLifeHours;

    public JobConfig(Properties p) {
        this.bootstrap = envOr(p, "kafka.bootstrap.servers", "kafka:9092");
        this.groupId = envOr(p, "kafka.group.id", "flink-jobs");
        String channels = envOr(p, "raw.channels", "network");
        this.rawTopics = Arrays.stream(channels.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .map(c -> c.contains("-") ? c : Topics.rawEvents(Channel.fromCode(c).getCode()))
                .collect(Collectors.toList());
        this.windowMinutes = intOr(p, "detector.window.minutes", 5);
        this.bruteForceMinCount = intOr(p, "detector.bruteforce.min-count", 20);
        this.bruteForcePortBlacklist = intSetOr(p, "detector.bruteforce.port-blacklist", "22,23,3389,3306,6379,21");
        this.ddosMinCount = intOr(p, "detector.ddos.min-count", 200);
        this.ddosPortWhitelist = intSetOr(p, "detector.ddos.port-whitelist", "80,443");
        this.portScanMinCount = intOr(p, "detector.portscan.min-count", 15);
        this.portScanIpWhitelist = strSetOr(p, "detector.portscan.ip-whitelist", "");
        this.iocSource = envOr(p, "detector.ioc.source", "memory");
        this.bloomFilterResource = envOr(p, "detector.ioc.bloom-resource", "ioc-ips.bf");
        this.iocCacheMaxSize = intOr(p, "detector.ioc.cache-max-size", 1024);
        this.uebaAnomalyZThreshold = doubleOr(p, "ueba.anomaly.z-threshold", 2.0);
        this.uebaRiskHalfLifeHours = longOr(p, "ueba.risk.half-life-hours", 6L);
    }

    public static JobConfig load() {
        Properties p = new Properties();
        try (InputStream in = JobConfig.class.getClassLoader().getResourceAsStream("flink-jobs.properties")) {
            if (in != null) {
                p.load(in);
            }
        } catch (Exception e) {
            log.warn("加载 flink-jobs.properties 失败，使用默认值: {}", e.getMessage());
        }
        return new JobConfig(p);
    }

    public String bootstrap() { return bootstrap; }
    public String groupId() { return groupId; }
    public List<String> rawTopics() { return rawTopics; }
    public int windowMinutes() { return windowMinutes; }
    public int bruteForceMinCount() { return bruteForceMinCount; }
    public Set<Integer> bruteForcePortBlacklist() { return bruteForcePortBlacklist; }
    public int ddosMinCount() { return ddosMinCount; }
    public Set<Integer> ddosPortWhitelist() { return ddosPortWhitelist; }
    public int portScanMinCount() { return portScanMinCount; }
    public Set<String> portScanIpWhitelist() { return portScanIpWhitelist; }
    public String iocSource() { return iocSource; }
    public String bloomFilterResource() { return bloomFilterResource; }
    public int iocCacheMaxSize() { return iocCacheMaxSize; }
    public double uebaAnomalyZThreshold() { return uebaAnomalyZThreshold; }
    public long uebaRiskHalfLifeHours() { return uebaRiskHalfLifeHours; }

    private static String envOr(Properties p, String key, String def) {
        String env = System.getenv(toEnv(key));
        if (env != null && !env.isBlank()) {
            return env;
        }
        return p.getProperty(key, def);
    }

    private static int intOr(Properties p, String key, int def) {
        try {
            return Integer.parseInt(envOr(p, key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long longOr(Properties p, String key, long def) {
        try {
            return Long.parseLong(envOr(p, key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double doubleOr(Properties p, String key, double def) {
        try {
            return Double.parseDouble(envOr(p, key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static Set<Integer> intSetOr(Properties p, String key, String def) {
        String v = envOr(p, key, def);
        Set<Integer> set = new HashSet<>();
        for (String s : v.split(",")) {
            s = s.trim();
            if (!s.isEmpty()) {
                try {
                    set.add(Integer.parseInt(s));
                } catch (NumberFormatException ignored) {
                    // 跳过非整数
                }
            }
        }
        return set;
    }

    private static Set<String> strSetOr(Properties p, String key, String def) {
        String v = envOr(p, key, def);
        Set<String> set = new HashSet<>();
        for (String s : v.split(",")) {
            s = s.trim();
            if (!s.isEmpty()) {
                set.add(s);
            }
        }
        return set;
    }

    private static String toEnv(String key) {
        return "DLP_" + key.toUpperCase().replace('.', '_').replace('-', '_');
    }

    /** 暴露部分可写副本，便于测试构造。 */
    public static JobConfig forTests(String bootstrap, int windowMinutes, int bruteForceMinCount,
                                     Set<Integer> bruteForcePorts, int ddosMinCount, Set<Integer> ddosPorts,
                                     int portScanMinCount, Set<String> portScanIps) {
        Properties p = new Properties();
        p.setProperty("kafka.bootstrap.servers", bootstrap);
        p.setProperty("detector.window.minutes", String.valueOf(windowMinutes));
        p.setProperty("detector.bruteforce.min-count", String.valueOf(bruteForceMinCount));
        p.setProperty("detector.bruteforce.port-blacklist", String.join(",", bruteForcePorts.stream().map(String::valueOf).toList()));
        p.setProperty("detector.ddos.min-count", String.valueOf(ddosMinCount));
        p.setProperty("detector.ddos.port-whitelist", String.join(",", ddosPorts.stream().map(String::valueOf).toList()));
        p.setProperty("detector.portscan.min-count", String.valueOf(portScanMinCount));
        p.setProperty("detector.portscan.ip-whitelist", String.join(",", portScanIps));
        return new JobConfig(p);
    }
}
