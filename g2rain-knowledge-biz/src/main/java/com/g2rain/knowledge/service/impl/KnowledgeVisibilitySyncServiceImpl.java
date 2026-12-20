package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.utils.Moments;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.milvus.MilvusKnowledgeClient;
import com.g2rain.knowledge.client.milvus.MilvusProperties;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.KnowledgeReleaseDao;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeReleasePo;
import com.g2rain.knowledge.dto.KnowledgeReleaseSelectDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.enums.KnowledgeVisibility;
import com.g2rain.knowledge.service.KnowledgeVisibilitySyncService;
import com.g2rain.knowledge.task.KnowledgeSyncTaskService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Slf4j
@Service
public class KnowledgeVisibilitySyncServiceImpl implements KnowledgeVisibilitySyncService {
    @Resource
    private KnowledgeItemDao knowledgeItemDao;
    @Resource
    private KnowledgeReleaseDao knowledgeReleaseDao;
    @Resource
    private MilvusKnowledgeClient milvusKnowledgeClient;
    @Resource
    private MilvusProperties milvusProperties;
    @Resource
    private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Resource
    private ElasticsearchProperties elasticsearchProperties;
    @Resource
    private KnowledgeSyncTaskService knowledgeSyncTaskService;

    @Value("${g2rain.knowledge.tasks.scheduler.enabled:false}")
    private boolean schedulerEnabled;

    @Override
    @Transactional
    public void syncActiveRevision(Long knowledgeId) {
        KnowledgeItemPo item = knowledgeItemDao.selectById(knowledgeId);
        if (item == null) {
            log.warn("visibility sync skipped: item missing knowledgeId={}", knowledgeId);
            return;
        }
        String visibility = KnowledgeVisibility.parse(item.getVisibility()).name();
        KnowledgeReleaseSelectDto query = new KnowledgeReleaseSelectDto();
        query.setOrganId(item.getOrganId());
        query.setKnowledgeId(knowledgeId);
        List<KnowledgeReleasePo> releases = knowledgeReleaseDao.selectList(query);
        if (releases.isEmpty() || Objects.isNull(releases.getFirst().getActiveRevisionId())) {
            log.info("visibility sync skipped: no active revision knowledgeId={} visibility={}", knowledgeId, visibility);
            return;
        }
        Long revisionId = releases.getFirst().getActiveRevisionId();
        long nextVersion = (item.getProjectionVersion() == null ? 0L : item.getProjectionVersion()) + 1L;
        KnowledgeItemPo bump = new KnowledgeItemPo();
        bump.setId(item.getId());
        bump.setVersion(item.getVersion());
        bump.setProjectionVersion(nextVersion);
        bump.setUpdateTime(Moments.now());
        if (knowledgeItemDao.updateByVersion(bump) != 1) {
            throw new BusinessException(KnowledgeErrorCode.VISIBILITY_VERSION_CONFLICT);
        }

        knowledgeSyncTaskService.enqueueProjection(
            item.getOrganId(), knowledgeId, revisionId, nextVersion, visibility, true);

        if (schedulerEnabled) {
            return;
        }
        if (elasticsearchProperties.isEnabled()) {
            elasticsearchKnowledgeClient.enablePublishedRevision(
                item.getOrganId(), knowledgeId, revisionId, visibility, nextVersion);
        } else {
            milvusKnowledgeClient.setVisibility(
                milvusProperties.getCollectionName(), item.getOrganId(), revisionId, visibility);
        }
    }
}
