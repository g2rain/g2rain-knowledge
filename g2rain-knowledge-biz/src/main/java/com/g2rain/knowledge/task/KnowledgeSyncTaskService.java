package com.g2rain.knowledge.task;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.utils.Moments;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import com.g2rain.knowledge.dto.KnowledgeTaskSelectDto;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 入队 SYNC 任务：PROJECTION（主题投影版本）与 ANNOTATION（修订标注代次）。
 */
@Service
public class KnowledgeSyncTaskService {

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    @Resource
    private KnowledgeTaskDao knowledgeTaskDao;

    private IdGenerator idGenerator;

    @Qualifier("idGenerator")
    @Autowired(required = false)
    public void setIdGenerator(IdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Transactional
    public Long enqueueProjection(Long organId, Long knowledgeId, Long revisionId,
                                  long projectionVersion, String visibility, boolean searchable) {
        String key = "sync:projection:" + organId + ":" + knowledgeId + ":" + projectionVersion;
        KnowledgeTaskPo existing = findByKey(organId, key);
        if (existing != null) {
            return existing.getId();
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("knowledgeId", knowledgeId);
        snapshot.put("revisionId", revisionId);
        snapshot.put("projectionVersion", projectionVersion);
        snapshot.put("visibility", visibility);
        snapshot.put("searchable", searchable);

        KnowledgeTaskPo task = baseSync(organId, knowledgeId, revisionId, key);
        task.setSyncType(KnowledgeTaskClaimService.PROJECTION);
        task.setProjectionVersion(projectionVersion);
        task.setInputSnapshot(JSON.obj2str(snapshot));
        return insertIgnoreDuplicate(task, organId, key);
    }

    @Transactional
    public Long enqueueAnnotation(Long organId, Long knowledgeId, Long revisionId, long annotationGeneration) {
        String key = "sync:annotation:" + organId + ":" + revisionId + ":" + annotationGeneration;
        KnowledgeTaskPo existing = findByKey(organId, key);
        if (existing != null) {
            return existing.getId();
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("knowledgeId", knowledgeId);
        snapshot.put("revisionId", revisionId);
        snapshot.put("annotationGeneration", annotationGeneration);

        KnowledgeTaskPo task = baseSync(organId, knowledgeId, revisionId, key);
        task.setSyncType(KnowledgeTaskClaimService.ANNOTATION);
        task.setAnnotationGeneration(annotationGeneration);
        task.setInputSnapshot(JSON.obj2str(snapshot));
        return insertIgnoreDuplicate(task, organId, key);
    }

    private KnowledgeTaskPo baseSync(Long organId, Long knowledgeId, Long revisionId, String key) {
        KnowledgeTaskPo task = new KnowledgeTaskPo();
        task.setId(idGenerator.generateId());
        task.setOrganId(organId);
        task.setKnowledgeId(knowledgeId);
        task.setRevisionId(revisionId);
        task.setTaskType(KnowledgeTaskClaimService.SYNC);
        task.setTaskStatus("PENDING");
        task.setIdempotencyKey(key);
        task.setAttemptNo(0);
        task.setLeaseGeneration(0L);
        task.setCancelRequested(Boolean.FALSE);
        task.setAvailableTime(KnowledgeTaskSchedule.immediate());
        task.setTraceId(PrincipalContextHolder.getTraceId());
        task.setCreateTime(Moments.now());
        task.setUpdateTime(task.getCreateTime());
        return task;
    }

    private Long insertIgnoreDuplicate(KnowledgeTaskPo task, Long organId, String key) {
        try {
            knowledgeTaskDao.insert(task);
            return task.getId();
        } catch (DuplicateKeyException duplicate) {
            KnowledgeTaskPo raced = findByKey(organId, key);
            if (raced != null) {
                return raced.getId();
            }
            throw duplicate;
        }
    }

    private KnowledgeTaskPo findByKey(Long organId, String key) {
        KnowledgeTaskSelectDto query = new KnowledgeTaskSelectDto();
        query.setOrganId(organId);
        query.setIdempotencyKey(key);
        List<KnowledgeTaskPo> found = knowledgeTaskDao.selectList(query);
        return found.isEmpty() ? null : found.getFirst();
    }
}
