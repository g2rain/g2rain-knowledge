package com.g2rain.knowledge.task;

import com.g2rain.common.utils.Moments;
import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 按优先级配额领取任务，并返回带 lease_generation 的 fencing 租约。
 */
@Service
public class KnowledgeTaskClaimService {

    public static final String SYNC = "SYNC";
    public static final String PROCESS = "PROCESS";
    public static final String PROJECTION = "PROJECTION";
    public static final String ANNOTATION = "ANNOTATION";

    @Resource
    private KnowledgeTaskDao knowledgeTaskDao;
    @Resource
    private TaskClaimQuotas taskClaimQuotas;

    public List<TaskLease> claimBatch(Long organId, String workerId, Duration leaseTtl) {
        LocalDateTime now = Moments.now();
        LocalDateTime expire = now.plus(leaseTtl);
        List<TaskLease> leases = new ArrayList<>();
        leases.addAll(claimFamily(organId, workerId, expire, now, SYNC, PROJECTION, taskClaimQuotas.getProjection()));
        leases.addAll(claimFamily(organId, workerId, expire, now, PROCESS, null, taskClaimQuotas.getProcess()));
        leases.addAll(claimFamily(organId, workerId, expire, now, SYNC, ANNOTATION, taskClaimQuotas.getAnnotation()));
        return leases;
    }

    private List<TaskLease> claimFamily(Long organId, String workerId, LocalDateTime expire, LocalDateTime now,
                                        String taskType, String syncType, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<KnowledgeTaskPo> candidates = organId == null
            ? knowledgeTaskDao.selectClaimCandidatesWithoutIsolation(null, taskType, syncType, now, limit)
            : knowledgeTaskDao.selectClaimCandidates(organId, taskType, syncType, now, limit);
        List<TaskLease> claimed = new ArrayList<>();
        for (KnowledgeTaskPo candidate : candidates) {
            TaskLease lease = tryClaim(candidate, workerId, expire, now);
            if (lease != null) {
                claimed.add(lease);
            }
        }
        return claimed;
    }

    public TaskLease tryClaim(KnowledgeTaskPo task, String workerId, LocalDateTime leaseExpireTime, LocalDateTime now) {
        if (task == null || task.getId() == null || task.getOrganId() == null || task.getVersion() == null) {
            return null;
        }
        int rows = knowledgeTaskDao.claim(task.getOrganId(), task.getId(), task.getVersion(), workerId, leaseExpireTime, now);
        if (rows != 1) {
            return null;
        }
        KnowledgeTaskPo refreshed = knowledgeTaskDao.selectByIdWithoutIsolation(task.getId());
        if (refreshed == null || !Objects.equals(workerId, refreshed.getLeaseOwner())) {
            return null;
        }
        long generation = refreshed.getLeaseGeneration() == null ? 0L : refreshed.getLeaseGeneration();
        return new TaskLease(refreshed.getId(), refreshed.getOrganId(), refreshed.getRevisionId(),
            refreshed.getTaskType(), refreshed.getSyncType(), workerId, generation, leaseExpireTime);
    }

    public boolean complete(TaskLease lease, Integer expectedVersion) {
        if (lease == null) {
            return false;
        }
        return knowledgeTaskDao.complete(lease.organId(), lease.taskId(), lease.workerId(), lease.generation(),
            expectedVersion, Moments.now()) == 1;
    }

    public boolean fail(TaskLease lease, Integer expectedVersion, String errorCode, String errorSummary) {
        if (lease == null) {
            return false;
        }
        return knowledgeTaskDao.fail(lease.organId(), lease.taskId(), lease.workerId(), lease.generation(),
            expectedVersion, errorCode, errorSummary, Moments.now()) == 1;
    }
}
