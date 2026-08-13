package com.dlp.platform.common.storage.nebula;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * NebulaGraph 连接与图 schema 配置。
 * 通过 dlp.graph.nebula.* 配置；dlp.graph.provider=nebula 时启用 {@link NebulaGraphStore}。
 */
@ConfigurationProperties(prefix = "dlp.graph.nebula")
public class NebulaGraphProperties {

    /** graphd 地址列表，形如 host:port（默认端口 9669）。 */
    private List<String> hosts = new ArrayList<>(List.of("127.0.0.1:9669"));

    /** 登录用户名。 */
    private String username = "root";

    /** 登录密码。 */
    private String password = "nebula";

    /** 使用的图空间名。服务启动时若不存在会自动创建。 */
    private String space = "dlp_graph";

    /** 连接池最大连接数。 */
    private int maxConnSize = 10;

    /** 连接池最小空闲连接数。 */
    private int minConnSize = 2;

    /** SessionPool 执行重试次数。 */
    private int retryTimes = 3;

    /** 重试间隔（毫秒）。 */
    private int intervalTimeMs = 1000;

    /** 连接超时（毫秒）。 */
    private int timeoutMs = 5000;

    /** partition 数（自动建图空间时使用）。 */
    private int partitionNum = 10;

    /** 副本数（自动建图空间时使用；单机部署为 1）。 */
    private int replicaFactor = 1;

    /** 是否在启动时自动创建 space 与 schema（tag/edge/index）。 */
    private boolean autoInitSchema = true;

    public List<String> getHosts() {
        return hosts;
    }

    public void setHosts(List<String> hosts) {
        this.hosts = hosts;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getSpace() {
        return space;
    }

    public void setSpace(String space) {
        this.space = space;
    }

    public int getMaxConnSize() {
        return maxConnSize;
    }

    public void setMaxConnSize(int maxConnSize) {
        this.maxConnSize = maxConnSize;
    }

    public int getMinConnSize() {
        return minConnSize;
    }

    public void setMinConnSize(int minConnSize) {
        this.minConnSize = minConnSize;
    }

    public int getRetryTimes() {
        return retryTimes;
    }

    public void setRetryTimes(int retryTimes) {
        this.retryTimes = retryTimes;
    }

    public int getIntervalTimeMs() {
        return intervalTimeMs;
    }

    public void setIntervalTimeMs(int intervalTimeMs) {
        this.intervalTimeMs = intervalTimeMs;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public int getPartitionNum() {
        return partitionNum;
    }

    public void setPartitionNum(int partitionNum) {
        this.partitionNum = partitionNum;
    }

    public int getReplicaFactor() {
        return replicaFactor;
    }

    public void setReplicaFactor(int replicaFactor) {
        this.replicaFactor = replicaFactor;
    }

    public boolean isAutoInitSchema() {
        return autoInitSchema;
    }

    public void setAutoInitSchema(boolean autoInitSchema) {
        this.autoInitSchema = autoInitSchema;
    }
}
