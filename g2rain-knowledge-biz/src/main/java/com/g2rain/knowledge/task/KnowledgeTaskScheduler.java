package com.g2rain.knowledge.task;

import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * 按配额轮询领取任务；PROJECTION 优先于 PROCESS，PROCESS 优先于 ANNOTATION。
 * 默认关闭，待旧 PROCESS 消费者退出并启用 SYNC 后打开。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "g2rain.knowledge.tasks.scheduler", name = "enabled", havingValue = "true")
public class KnowledgeTaskScheduler {

    private final String workerId = "scheduler-" + UUID.randomUUID();

    @Resource
    private KnowledgeTaskClaimService knowledgeTaskClaimService;
    @Resource
    private KnowledgeTaskDao knowledgeTaskDao;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Resource private KnowledgeTaskAsyncExecutor processExecutor;

    @Scheduled(fixedDelayString = "${g2rain.knowledge.tasks.scheduler.fixed-delay-ms:2000}")
    public void poll() {
        // 全局领取：organId 为空表示跨机构候选；仍按租约 fencing。
        PrincipalContextHolder.runWith(PrincipalContext.of(), () -> {
            List<TaskLease> leases = knowledgeTaskClaimService.claimBatch(null, workerId, Duration.ofMinutes(5));
            for (TaskLease lease : leases) {
                if (KnowledgeTaskClaimService.PROCESS.equals(lease.taskType())) {
                    processExecutor.executeClaimed(lease);
                } else if (KnowledgeTaskClaimService.SYNC.equals(lease.taskType())) {
                    applicationEventPublisher.publishEvent(new KnowledgeSyncTaskRequestedEvent(lease));
                    log.info("dispatched SYNC task: taskId={}, syncType={}, leaseGeneration={}",
                        lease.taskId(), lease.syncType(), lease.generation());
                } else {
                    KnowledgeTaskPo task = knowledgeTaskDao.selectByIdWithoutIsolation(lease.taskId());
                    log.warn("claimed unknown task type: taskId={}, taskType={}, leaseGeneration={}",
                        lease.taskId(),
                        task == null ? null : task.getTaskType(),
                        lease.generation());
                }
            }
        });
    }
}
