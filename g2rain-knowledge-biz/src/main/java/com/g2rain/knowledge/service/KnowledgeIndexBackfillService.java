package com.g2rain.knowledge.service;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.storage.KnowledgeStorageClient;
import com.g2rain.knowledge.dao.*;
import com.g2rain.knowledge.dao.po.KnowledgeReleasePo;
import com.g2rain.knowledge.domain.ContentHashes;
import com.g2rain.knowledge.dto.KnowledgeChunkSelectDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@lombok.extern.slf4j.Slf4j
@Service
public class KnowledgeIndexBackfillService {

    @Resource private KnowledgeAccessService access;
    @Resource private KnowledgeReleaseDao releases;
    @Resource private KnowledgeRevisionDao revisions;
    @Resource private KnowledgeItemDao items;
    @Resource private KnowledgeChunkDao chunks;
    @Resource private KnowledgeStorageClient storage;
    @Resource private KnowledgeIndexService index;
    @Resource private ElasticsearchKnowledgeClient elasticsearch;
    @Resource private ElasticsearchProperties properties;

    public Page run(Long revisionId, long afterId, int limit, boolean dryRun) {
        access.requireAdminCompany();
        Long organId = access.requireOrganId();
        if (!dryRun && !properties.isEnabled()) {
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        var rows = releases.selectBackfillPage(organId, revisionId, afterId, limit + 1);
        var results = new ArrayList<Entry>();
        for (var release : rows.stream().limit(limit).toList()) {
            results.add(backfill(release, organId, dryRun));
        }
        Long next = rows.size() > limit ? rows.get(limit - 1).getId() : null;
        if (revisionId != null && results.isEmpty() && afterId == 0) {
            results.add(new Entry(null, revisionId, 0, "NOT_ACTIVE"));
        }
        return new Page(dryRun, results, next);
    }

    private Entry backfill(KnowledgeReleasePo release, Long organId, boolean dryRun) {
        Long revisionId = release.getActiveRevisionId();
        Long knowledgeId = release.getKnowledgeId();
        int count = 0;
        String stage = "VALIDATION";
        try {
            var revision = revisions.selectById(revisionId);
            var item = items.selectById(knowledgeId);
            if (revision == null || item == null || !Objects.equals(revision.getOrganId(), organId)
                || !Objects.equals(item.getOrganId(), organId) || !Objects.equals(revision.getKnowledgeId(), knowledgeId)) {
                return new Entry(knowledgeId, revisionId, count, "INVALID_ACTIVE_REVISION");
            }
            var query = new KnowledgeChunkSelectDto();
            query.setRevisionId(revisionId);
            var manifest = chunks.selectList(query);
            count = manifest.size();
            if (count == 0 || revision.getParsedStoragePath() == null || revision.getParsedStoragePath().isBlank()) {
                return new Entry(knowledgeId, revisionId, count, "MISSING_ARTIFACT");
            }
            for (var chunk : manifest) {
                String content;
                try {
                    content = storage.readParsedChunk(revision.getParsedStoragePath(), chunk.getSourceLocator());
                    String input = storage.readChunkForEmbedding(revision.getParsedStoragePath(), chunk.getSourceLocator());
                    if (input == null || input.isBlank()) {
                        return new Entry(knowledgeId, revisionId, count, "MISSING_ARTIFACT");
                    }
                } catch (RuntimeException unavailable) {
                    return new Entry(knowledgeId, revisionId, count, "MISSING_ARTIFACT");
                }
                if (content == null || !ContentHashes.sha256Utf8(content).equalsIgnoreCase(chunk.getContentSha256())) {
                    return new Entry(knowledgeId, revisionId, count, "CONTENT_MISMATCH");
                }
            }
            if (dryRun) {
                return new Entry(knowledgeId, revisionId, count, "READY");
            }
            stage = "INDEX_BUILD";
            index.index(revisionId);
            stage = "PUBLICATION_CHECK";
            var currentRelease = releases.selectById(release.getId());
            var currentItem = items.selectById(knowledgeId);
            if (currentRelease == null || currentItem == null
                || !"PUBLISHED".equals(currentRelease.getReleaseStatus())
                || !Objects.equals(currentRelease.getActiveRevisionId(), revisionId)
                || !Objects.equals(currentItem.getProjectionVersion(), item.getProjectionVersion())) {
                return new Entry(knowledgeId, revisionId, count, "STATE_CHANGED");
            }
            String visibility = "PUBLIC".equals(currentItem.getVisibility()) ? "PUBLIC" : "PRIVATE";
            stage = "ENABLE_SEARCH";
            elasticsearch.enablePublishedRevision(organId, knowledgeId, revisionId, visibility,
                Objects.requireNonNullElse(currentItem.getProjectionVersion(), 0L));
            stage = "VERIFY_SEARCH";
            long searchableCount = elasticsearch.countSearchableRevision(organId, knowledgeId, revisionId, visibility);
            log.info("Backfill search verification: organId={}, revisionId={}, readAlias={}, expected={}, actual={}",
                organId, revisionId, properties.getReadAlias(), count, searchableCount);
            if (searchableCount != count) {
                return new Entry(knowledgeId, revisionId, count, "SEARCHABLE_COUNT_MISMATCH");
            }
            return new Entry(knowledgeId, revisionId, count, "INDEXED");
        } catch (RuntimeException failure) {
            log.warn("Backfill failed: organId={}, knowledgeId={}, revisionId={}, stage={}, exceptionType={}",
                organId, knowledgeId, revisionId, stage, failure.getClass().getSimpleName());
            return new Entry(knowledgeId, revisionId, count, stage + "_FAILED");
        }
    }

    public record Entry(Long knowledgeId, Long revisionId, int chunkCount, String status) {}
    public record Page(boolean dryRun, List<Entry> entries, Long nextAfterId) {}
}
