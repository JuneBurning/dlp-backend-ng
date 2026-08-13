package com.dlp.platform.common.storage.nebula;

import com.dlp.platform.common.storage.GraphStore;
import com.vesoft.nebula.client.graph.NebulaPoolConfig;
import com.vesoft.nebula.client.graph.SessionPoolConfig;
import com.vesoft.nebula.client.graph.data.HostAddress;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.net.NebulaPool;
import com.vesoft.nebula.client.graph.net.Session;
import com.vesoft.nebula.client.graph.SessionPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * NebulaGraph 接入配置。仅当 {@code dlp.graph.provider=nebula} 时启用，
 * 覆盖 platform-common 默认的 InMemoryGraphStore。
 *
 * <p>启动流程：
 * <ol>
 *   <li>用临时 NebulaPool + Session 连接 graphd，创建 space 与 tag/edge/index（若开启 autoInitSchema）；</li>
 *   <li>构建绑定该 space 的 SessionPool（线程安全、自动重试、故障隔离）供 NebulaGraphStore 使用。</li>
 * </ol>
 */
@Configuration
@EnableConfigurationProperties(NebulaGraphProperties.class)
@ConditionalOnProperty(prefix = "dlp.graph", name = "provider", havingValue = "nebula")
public class NebulaGraphConfiguration {

    private static final Logger log = LoggerFactory.getLogger(NebulaGraphConfiguration.class);

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(SessionPool.class)
    public SessionPool nebulaSessionPool(NebulaGraphProperties props) {
        List<HostAddress> addresses = parseHosts(props.getHosts());
        if (props.isAutoInitSchema()) {
            initSchema(props, addresses);
        }
        SessionPoolConfig config = new SessionPoolConfig(
                addresses, props.getSpace(), props.getUsername(), props.getPassword());
        config.setMaxSessionSize(props.getMaxConnSize());
        config.setMinSessionSize(props.getMinConnSize());
        config.setRetryTimes(props.getRetryTimes());
        config.setIntervalTime(props.getIntervalTimeMs());
        config.setWaitTime(props.getTimeoutMs());
        SessionPool pool = new SessionPool(config);
        if (!pool.init()) {
            throw new NebulaGraphException("NebulaGraph SessionPool 初始化失败，space=" + props.getSpace());
        }
        log.info("NebulaGraph SessionPool 就绪 hosts={} space={}", props.getHosts(), props.getSpace());
        return pool;
    }

    @Bean
    @ConditionalOnMissingBean(GraphStore.class)
    public GraphStore nebulaGraphStore(SessionPool sessionPool) {
        return new NebulaGraphStore(sessionPool);
    }

    /** 用临时 NebulaPool + Session 创建 space 与 schema（幂等 IF NOT EXISTS）。 */
    private void initSchema(NebulaGraphProperties props, List<HostAddress> addresses) {
        NebulaPool pool = new NebulaPool();
        Session session = null;
        try {
            NebulaPoolConfig poolConfig = new NebulaPoolConfig();
            poolConfig.setMaxConnSize(2);
            if (!pool.init(addresses, poolConfig)) {
                throw new NebulaGraphException("NebulaGraph 连接池初始化失败 hosts=" + props.getHosts());
            }
            session = pool.getSession(props.getUsername(), props.getPassword(), false);

            String createSpace = String.format(
                    "CREATE SPACE IF NOT EXISTS %s (partition_num = %d, replica_factor = %d, "
                            + "vid_type = FIXED_STRING(256));",
                    props.getSpace(), props.getPartitionNum(), props.getReplicaFactor());
            run(session, createSpace);
            // space 创建后需等待元数据同步（heartbeat 周期），重试 USE。
            useSpaceWithRetry(session, props.getSpace());

            run(session, "CREATE TAG IF NOT EXISTS entity(tenant_id string, entity_id string);");
            run(session, "CREATE EDGE IF NOT EXISTS rel(tenant_id string, rel_type string, "
                    + "weight double, observed_at int);");
            run(session, "CREATE TAG INDEX IF NOT EXISTS idx_entity_tenant ON entity(tenant_id(64));");
            run(session, "CREATE EDGE INDEX IF NOT EXISTS idx_rel_tenant ON rel(tenant_id(64));");
            log.info("NebulaGraph schema 就绪 space={}", props.getSpace());
        } catch (NebulaGraphException e) {
            throw e;
        } catch (Exception e) {
            throw new NebulaGraphException("NebulaGraph schema 初始化失败", e);
        } finally {
            if (session != null) {
                session.release();
            }
            pool.close();
        }
    }

    private void useSpaceWithRetry(Session session, String space) throws Exception {
        Exception last = null;
        for (int i = 0; i < 20; i++) {
            try {
                ResultSet rs = session.execute("USE " + space + ";");
                if (rs.isSucceeded()) {
                    return;
                }
                last = new NebulaGraphException("USE " + space + " 失败: " + rs.getErrorMessage());
            } catch (Exception e) {
                last = e;
            }
            Thread.sleep(1000);
        }
        throw new NebulaGraphException("等待 space 可用超时: " + space, last);
    }

    private void run(Session session, String ngql) throws Exception {
        ResultSet rs = session.execute(ngql);
        if (!rs.isSucceeded()) {
            throw new NebulaGraphException("schema nGQL 失败: " + rs.getErrorMessage() + " | " + ngql);
        }
        // DDL 需等待元数据传播，稍作等待避免后续依赖语句失败。
        Thread.sleep(200);
    }

    private static List<HostAddress> parseHosts(List<String> hosts) {
        List<HostAddress> result = new ArrayList<>();
        for (String h : hosts) {
            String[] parts = h.split(":");
            if (parts.length != 2) {
                throw new NebulaGraphException("非法的 NebulaGraph 地址（需 host:port）: " + h);
            }
            result.add(new HostAddress(parts[0].trim(), Integer.parseInt(parts[1].trim())));
        }
        return result;
    }
}
