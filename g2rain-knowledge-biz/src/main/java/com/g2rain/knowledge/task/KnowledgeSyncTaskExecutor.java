package com.g2rain.knowledge.task;

import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.milvus.MilvusKnowledgeClient;
import com.g2rain.knowledge.client.milvus.MilvusProperties;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationBatchPo;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import com.g2rain.knowledge.service.KnowledgeAnnotationService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;
import java.util.Objects;

/**
 * 执行已领取的 SYNC 任务：PROJECTION 写可见性投影，ANNOTATION 补标。
 */
@Slf4j
@Component
public class KnowledgeSyncTaskExecutor {

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    @Resource private KnowledgeTaskDao knowledgeTaskDao;
    @Resource private KnowledgeTaskClaimService knowledgeTaskClaimService;
    @Resource private KnowledgeItemDao knowledgeItemDao;
    @Resource private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Resource private ElasticsearchProperties elasticsearchProperties;
    @Resource private MilvusKnowledgeClient milvusKnowledgeClient;
    @Resource private MilvusProperties milvusProperties;
    @Resource private KnowledgeAnnotationService knowledgeAnnotationService;

    @Async("knowledgeTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void execute(KnowledgeSyncTaskRequestedEvent event) {
        TaskLease lease = event.lease();
        if (lease == null || lease.organId() == null) {
            return;
        }
        PrincipalContext scope = PrincipalContext.of();
        scope.setOrganId(lease.organId());
        PrincipalContextHolder.runWith(scope, () -> run(lease));
    }

    private void run(TaskLease lease) {
        KnowledgeTaskPo task = knowledgeTaskDao.selectById(lease.taskId());
        if (task == null || !Objects.equals(lease.workerId(), task.getLeaseOwner())
            || !Objects.equals(lease.generation(), task.getLeaseGeneration() == null ? 0L : task.getLeaseGeneration())) {
            log.warn("skip SYNC: lease fencing lost taskId={}, workerId={}", lease.taskId(), lease.workerId());
            return;
        }
        Integer version = task.getVersion();
        try {
            String syncType = lease.syncType() == null ? task.getSyncType() : lease.syncType();
            if (KnowledgeTaskClaimService.PROJECTION.equals(syncType)) {
                applyProjection(task);
            } else if (KnowledgeTaskClaimService.ANNOTATION.equals(syncType)) {
                if (!applyAnnotation(task)) {
                    knowledgeTaskDao.deferAnnotation(lease.organId(), lease.taskId(), lease.workerId(), lease.generation());
                    return;
                }
            } else {
                throw new IllegalStateException("unknown syncType=" + syncType);
            }
            if (!knowledgeTaskClaimService.complete(lease, version)) {
                log.warn("SYNC complete fencing rejected: taskId={}, generation={}", lease.taskId(), lease.generation());
            } else {
                log.info("SYNC completed: taskId={}, syncType={}", lease.taskId(), syncType);
            }
        } catch (Exception exception) {
            log.error("SYNC failed: taskId={}, traceId={}, code=SYNC_FAILED", lease.taskId(), task.getTraceId());
            knowledgeTaskClaimService.fail(lease, version, "SYNC_FAILED",
                "知识同步失败");
        }
    }

    @SuppressWarnings("unchecked")
    private void applyProjection(KnowledgeTaskPo task) {
        Map<String, Object> snapshot = JSON.str2obj(task.getInputSnapshot(), Map.class);
        Long knowledgeId = asLong(snapshot.get("knowledgeId"), task.getKnowledgeId());
        Long revisionId = asLong(snapshot.get("revisionId"), task.getRevisionId());
        long projectionVersion = asLong(snapshot.get("projectionVersion"), task.getProjectionVersion());
        String visibility = snapshot.get("visibility") == null ? "PRIVATE" : String.valueOf(snapshot.get("visibility"));
        boolean searchable = snapshot.get("searchable") == null || Boolean.parseBoolean(String.valueOf(snapshot.get("searchable")));

        KnowledgeItemPo item = knowledgeItemDao.selectById(knowledgeId);
        if (item != null && item.getProjectionVersion() != null && item.getProjectionVersion() > projectionVersion) {
            log.info("skip stale PROJECTION: knowledgeId={}, taskVersion={}, itemVersion={}",
                knowledgeId, projectionVersion, item.getProjectionVersion());
            return;
        }
        if (elasticsearchProperties.isEnabled()) {
            if (searchable) {
                elasticsearchKnowledgeClient.enablePublishedRevision(
                    task.getOrganId(), knowledgeId, revisionId, visibility, projectionVersion);
            } else {
                elasticsearchKnowledgeClient.setSearchable(
                    task.getOrganId(), knowledgeId, revisionId, false, projectionVersion);
            }
        } else if (searchable) {
            milvusKnowledgeClient.enablePublishedRevision(
                milvusProperties.getCollectionName(), task.getOrganId(), revisionId, visibility);
        } else {
            milvusKnowledgeClient.setSearchable(
                milvusProperties.getCollectionName(), task.getOrganId(), revisionId, false);
        }
    }

    private boolean applyAnnotation(KnowledgeTaskPo task) {
        Long revisionId = task.getRevisionId();
        if (revisionId == null) {
            throw new IllegalStateException("ANNOTATION requires revisionId");
        }
        KnowledgeAnnotationBatchPo batch = knowledgeAnnotationService.annotateOrDefer(revisionId);
        if (batch != null && "PENDING".equalsIgnoreCase(batch.getBatchStatus())) {
            // 待补偿：完成当前领取，由后续低频补标任务再入队；避免租约空转
            log.info("ANNOTATION deferred PENDING: revisionId={}, batchId={}", revisionId, batch.getId());
            return false;
        }
        return true;
    }

    private static Long asLong(Object value, Long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null) {
            return Long.valueOf(String.valueOf(value));
        }
        return fallback == null ? 0L : fallback;
    }

}
