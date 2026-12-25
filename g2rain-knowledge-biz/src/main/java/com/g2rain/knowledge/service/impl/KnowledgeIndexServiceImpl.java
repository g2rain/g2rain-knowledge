package com.g2rain.knowledge.service.impl;

import com.g2rain.knowledge.client.elasticsearch.ElasticsearchChunkDocument;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.milvus.MilvusIndexEntity;
import com.g2rain.knowledge.client.milvus.MilvusKnowledgeClient;
import com.g2rain.knowledge.client.milvus.MilvusProperties;
import com.g2rain.knowledge.client.model.EmbeddingClient;
import com.g2rain.knowledge.client.model.EmbeddingProperties;
import com.g2rain.knowledge.client.storage.KnowledgeStorageClient;
import com.g2rain.knowledge.dao.KnowledgeChunkDao;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.KnowledgeRevisionDao;
import com.g2rain.knowledge.dao.po.KnowledgeChunkPo;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeRevisionPo;
import com.g2rain.knowledge.domain.ContentHashes;
import com.g2rain.knowledge.dto.KnowledgeChunkSelectDto;
import com.g2rain.knowledge.service.KnowledgeIndexService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class KnowledgeIndexServiceImpl implements KnowledgeIndexService {

    @Resource private KnowledgeRevisionDao knowledgeRevisionDao;
    @Resource private KnowledgeItemDao knowledgeItemDao;
    @Resource private KnowledgeChunkDao knowledgeChunkDao;
    @Resource private KnowledgeStorageClient knowledgeStorageClient;
    @Resource private EmbeddingClient embeddingClient;
    @Resource private EmbeddingProperties embeddingProperties;
    @Resource private MilvusKnowledgeClient milvusKnowledgeClient;
    @Resource private MilvusProperties milvusProperties;
    @Resource private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Resource private ElasticsearchProperties elasticsearchProperties;

    @Override
    public void index(Long revisionId) {
        KnowledgeRevisionPo revision = knowledgeRevisionDao.selectById(revisionId);
        KnowledgeItemPo item = knowledgeItemDao.selectById(revision.getKnowledgeId());
        KnowledgeChunkSelectDto query = new KnowledgeChunkSelectDto();
        query.setRevisionId(revisionId);
        List<KnowledgeChunkPo> chunks = knowledgeChunkDao.selectList(query);
        List<String> rawContents = chunks.stream()
            .map(c -> knowledgeStorageClient.readParsedChunk(revision.getParsedStoragePath(), c.getSourceLocator()))
            .toList();
        List<String> embeddingContents = chunks.stream()
            .map(c -> knowledgeStorageClient.readChunkForEmbedding(revision.getParsedStoragePath(), c.getSourceLocator()))
            .toList();
        var logger = org.slf4j.LoggerFactory.getLogger(KnowledgeIndexServiceImpl.class);
        logger.info("Index embedding start: revisionId={}, chunks={}, dimension={}",
            revisionId, embeddingContents.size(), embeddingProperties.getDimension());
        List<float[]> vectors = embeddingClient.embed(embeddingContents);
        logger.info("Index embedding complete: revisionId={}, vectors={}, firstDimension={}",
            revisionId, vectors.size(), vectors.isEmpty() ? 0 : vectors.getFirst().length);
        String embeddingProfile = embeddingProperties.getModelName() + "-" + embeddingProperties.getDimension();
        String visibility = item == null || item.getVisibility() == null || item.getVisibility().isBlank()
            ? "PRIVATE" : item.getVisibility();
        long projectionVersion = item == null || item.getProjectionVersion() == null ? 0L : item.getProjectionVersion();
        Long annotationGeneration = revision.getAnnotationGeneration() == null ? 0L : revision.getAnnotationGeneration();

        if (elasticsearchProperties.isEnabled()) {
            List<ElasticsearchChunkDocument> documents = java.util.stream.IntStream.range(0, chunks.size()).mapToObj(i -> {
                KnowledgeChunkPo c = chunks.get(i);
                String content = rawContents.get(i);
                String docId = revision.getOrganId() + "_" + revision.getKnowledgeId() + "_" + revisionId + "_" + c.getId();
                return new ElasticsearchChunkDocument(
                    docId,
                    String.valueOf(revision.getOrganId()),
                    String.valueOf(revision.getKnowledgeId()),
                    String.valueOf(revisionId),
                    String.valueOf(c.getId()),
                    item == null || item.getDomainId() == null ? null : String.valueOf(item.getDomainId()),
                    visibility,
                    revision.getSourceType(),
                    embeddingProfile,
                    false,
                    item == null ? null : item.getKnowledgeName(),
                    c.getTitlePath(),
                    content,
                    List.of(),
                    vectors.get(i),
                    c.getPageStart(),
                    c.getPageEnd(),
                    ContentHashes.sha256Utf8(content),
                    projectionVersion,
                    null,
                    null,
                    null,
                    annotationGeneration,
                    List.of(),
                    List.of(),
                    List.of(),
                    "DISABLED"
                );
            }).toList();
            elasticsearchKnowledgeClient.upsertStaged(documents);
            long indexedCount = elasticsearchKnowledgeClient.countRevision(revision.getOrganId(), revisionId);
            logger.info("ES staged count: revisionId={}, expected={}, actual={}", revisionId, documents.size(), indexedCount);
            if (indexedCount != documents.size()) {
                throw new IllegalStateException("Elasticsearch revision document count mismatch");
            }
        } else {
            milvusKnowledgeClient.validateSchema(milvusProperties.getCollectionName(), vectors.getFirst().length);
            List<MilvusIndexEntity> entities = java.util.stream.IntStream.range(0, chunks.size()).mapToObj(i -> {
                KnowledgeChunkPo c = chunks.get(i);
                return new MilvusIndexEntity(c.getId(), revision.getOrganId(), revision.getKnowledgeId(), revisionId,
                    List.of(), revision.getSourceType(), rawContents.get(i), c.getTitlePath(), c.getPageStart(), c.getPageEnd(),
                    embeddingProfile, visibility, vectors.get(i));
            }).toList();
            milvusKnowledgeClient.upsertStaged(milvusProperties.getCollectionName(), entities);
            long indexedCount = milvusKnowledgeClient.countRevision(milvusProperties.getCollectionName(), revision.getOrganId(), revisionId);
            if (indexedCount != entities.size()) {
                throw new IllegalStateException("Milvus revision entity count mismatch");
            }
            milvusKnowledgeClient.verifyStaged(milvusProperties.getCollectionName(), entities);
        }
    }
}
