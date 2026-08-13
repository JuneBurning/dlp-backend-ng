package com.dlp.platform.common.storage.milvus;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Milvus 连接配置。通过 dlp.vector.milvus.* 配置；
 * dlp.vector.provider=milvus 时启用 {@link MilvusVectorStore}。
 */
@ConfigurationProperties(prefix = "dlp.vector.milvus")
public class MilvusProperties {

    /** Milvus host。 */
    private String host = "127.0.0.1";

    /** Milvus 端口。 */
    private int port = 19530;

    /** 集合名。 */
    private String collection = "dlp_vectors";

    /** 向量维度（须与写入向量一致）。 */
    private int dimension = 128;

    /** 是否在启动时自动创建集合与索引。 */
    private boolean autoInitCollection = true;

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getCollection() {
        return collection;
    }

    public void setCollection(String collection) {
        this.collection = collection;
    }

    public int getDimension() {
        return dimension;
    }

    public void setDimension(int dimension) {
        this.dimension = dimension;
    }

    public boolean isAutoInitCollection() {
        return autoInitCollection;
    }

    public void setAutoInitCollection(boolean autoInitCollection) {
        this.autoInitCollection = autoInitCollection;
    }
}
