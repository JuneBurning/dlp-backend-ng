package com.dlp.platform.common.storage.milvus;

import com.dlp.platform.common.storage.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.param.ConnectParam;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.index.CreateIndexParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Milvus 接入配置。仅当 {@code dlp.vector.provider=milvus} 时启用，
 * 覆盖 platform-common 默认的 InMemoryVectorStore。
 */
@Configuration
@EnableConfigurationProperties(MilvusProperties.class)
@ConditionalOnProperty(prefix = "dlp.vector", name = "provider", havingValue = "milvus")
public class MilvusConfiguration {

    private static final Logger log = LoggerFactory.getLogger(MilvusConfiguration.class);

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(MilvusServiceClient.class)
    public MilvusServiceClient milvusServiceClient(MilvusProperties props) {
        MilvusServiceClient client = new MilvusServiceClient(ConnectParam.newBuilder()
                .withHost(props.getHost())
                .withPort(props.getPort())
                .build());
        if (props.isAutoInitCollection()) {
            initCollection(client, props);
        }
        log.info("Milvus 客户端就绪 {}:{} collection={}", props.getHost(), props.getPort(), props.getCollection());
        return client;
    }

    @Bean
    @ConditionalOnMissingBean(VectorStore.class)
    public VectorStore milvusVectorStore(MilvusServiceClient client, MilvusProperties props,
                                         ObjectMapper objectMapper) {
        return new MilvusVectorStore(client, props.getCollection(), objectMapper);
    }

    private void initCollection(MilvusServiceClient client, MilvusProperties props) {
        String collection = props.getCollection();
        R<Boolean> has = client.hasCollection(HasCollectionParam.newBuilder()
                .withCollectionName(collection).build());
        if (has.getData() != null && has.getData()) {
            loadCollection(client, collection);
            return;
        }
        FieldType idField = FieldType.newBuilder()
                .withName(MilvusVectorStore.F_ID).withDataType(DataType.VarChar)
                .withMaxLength(128).withPrimaryKey(true).withAutoID(false).build();
        FieldType tenantField = FieldType.newBuilder()
                .withName(MilvusVectorStore.F_TENANT).withDataType(DataType.VarChar)
                .withMaxLength(64).build();
        FieldType vectorField = FieldType.newBuilder()
                .withName(MilvusVectorStore.F_VECTOR).withDataType(DataType.FloatVector)
                .withDimension(props.getDimension()).build();
        FieldType metaField = FieldType.newBuilder()
                .withName(MilvusVectorStore.F_META).withDataType(DataType.VarChar)
                .withMaxLength(65535).build();

        R<?> create = client.createCollection(CreateCollectionParam.newBuilder()
                .withCollectionName(collection)
                .withDescription("DLP 语义检索向量集合")
                .addFieldType(idField)
                .addFieldType(tenantField)
                .addFieldType(vectorField)
                .addFieldType(metaField)
                .build());
        if (create.getStatus() != R.Status.Success.getCode()) {
            throw new MilvusStoreException("创建 Milvus 集合失败: " + create.getMessage());
        }
        R<?> index = client.createIndex(CreateIndexParam.newBuilder()
                .withCollectionName(collection)
                .withFieldName(MilvusVectorStore.F_VECTOR)
                .withIndexType(IndexType.IVF_FLAT)
                .withMetricType(MetricType.COSINE)
                .withExtraParam("{\"nlist\":128}")
                .withSyncMode(Boolean.TRUE)
                .build());
        if (index.getStatus() != R.Status.Success.getCode()) {
            throw new MilvusStoreException("创建 Milvus 索引失败: " + index.getMessage());
        }
        loadCollection(client, collection);
        log.info("Milvus 集合已创建并加载 collection={}", collection);
    }

    private void loadCollection(MilvusServiceClient client, String collection) {
        client.loadCollection(LoadCollectionParam.newBuilder()
                .withCollectionName(collection).build());
    }
}
