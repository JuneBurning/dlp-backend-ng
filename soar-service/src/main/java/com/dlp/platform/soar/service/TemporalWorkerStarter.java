package com.dlp.platform.soar.service;

import com.dlp.platform.soar.workflow.PlaybookActivitiesImpl;
import com.dlp.platform.soar.workflow.PlaybookWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Temporal Worker 生命周期（design.md §4.12）。仅当 {@code dlp.soar.engine.provider=temporal} 时启用。
 * 创建 {@link WorkerFactory} + Worker，注册 {@link PlaybookWorkflowImpl} 与 {@link PlaybookActivitiesImpl}
 * （委托平台 {@link ActionExecutor}），启动 poller。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.soar.engine", name = "provider", havingValue = "temporal")
public class TemporalWorkerStarter {

    private static final Logger log = LoggerFactory.getLogger(TemporalWorkerStarter.class);

    private final WorkflowClient client;
    private final ActionExecutor actionExecutor;
    private final String taskQueue;
    private WorkerFactory workerFactory;

    public TemporalWorkerStarter(WorkflowClient client, ActionExecutor actionExecutor,
                                 @Value("${dlp.soar.temporal.task-queue:soar-playbooks}") String taskQueue) {
        this.client = client;
        this.actionExecutor = actionExecutor;
        this.taskQueue = taskQueue;
    }

    @PostConstruct
    public void start() {
        workerFactory = WorkerFactory.newInstance(client);
        Worker worker = workerFactory.newWorker(taskQueue);
        worker.registerWorkflowImplementationTypes(PlaybookWorkflowImpl.class);
        worker.registerActivitiesImplementations(new PlaybookActivitiesImpl(actionExecutor));
        workerFactory.start();
        log.info("Temporal Worker 已启动 taskQueue={}", taskQueue);
    }

    @PreDestroy
    public void stop() {
        if (workerFactory != null && workerFactory.isStarted()) {
            workerFactory.shutdown();
            log.info("Temporal Worker 已停止 taskQueue={}", taskQueue);
        }
    }
}
