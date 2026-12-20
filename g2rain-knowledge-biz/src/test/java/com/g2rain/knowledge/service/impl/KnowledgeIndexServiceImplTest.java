package com.g2rain.knowledge.service.impl;

import com.g2rain.knowledge.client.elasticsearch.ElasticsearchChunkDocument;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeIndexServiceImplTest {

    @Mock private KnowledgeRevisionDao knowledgeRevisionDao;
    @Mock private KnowledgeItemDao knowledgeItemDao;
    @Mock private KnowledgeChunkDao knowledgeChunkDao;
    @Mock private KnowledgeStorageClient knowledgeStorageClient;
    @Mock private EmbeddingClient embeddingClient;
    @Mock private EmbeddingProperties embeddingProperties;
    @Mock private MilvusKnowledgeClient milvusKnowledgeClient;
    @Mock private MilvusProperties milvusProperties;
    @Mock private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Mock private ElasticsearchProperties elasticsearchProperties;
    @InjectMocks private KnowledgeIndexServiceImpl service;

    @Test
    void indexWritesElasticsearchWhenEnabled() {
        KnowledgeRevisionPo revision = new KnowledgeRevisionPo();
        revision.setId(100L);
        revision.setOrganId(1L);
        revision.setKnowledgeId(2L);
        revision.setSourceType("FILE");
        revision.setParsedStoragePath("parsed/path");
        revision.setAnnotationGeneration(3L);

        KnowledgeItemPo item = new KnowledgeItemPo();
        item.setId(2L);
        item.setDomainId(9L);
        item.setKnowledgeName("Doc");
        item.setVisibility("PRIVATE");
        item.setProjectionVersion(7L);

        KnowledgeChunkPo chunk = new KnowledgeChunkPo();
        chunk.setId(11L);
        chunk.setTitlePath("§1");
        chunk.setSourceLocator("chunk-0");
        chunk.setPageStart(1);
        chunk.setPageEnd(2);

        when(knowledgeRevisionDao.selectById(100L)).thenReturn(revision);
        when(knowledgeItemDao.selectById(2L)).thenReturn(item);
        when(knowledgeChunkDao.selectList(any())).thenReturn(List.of(chunk));
        when(knowledgeStorageClient.readParsedChunk(eq("parsed/path"), eq("chunk-0"))).thenReturn("body");
        when(knowledgeStorageClient.readChunkForEmbedding(eq("parsed/path"), eq("chunk-0"))).thenReturn("embed");
        when(embeddingClient.embed(List.of("embed"))).thenReturn(List.of(new float[]{0.1f, 0.2f}));
        when(embeddingProperties.getModelName()).thenReturn("qwen");
        when(embeddingProperties.getDimension()).thenReturn(4096);
        when(elasticsearchProperties.isEnabled()).thenReturn(true);
        when(elasticsearchKnowledgeClient.countRevision(1L, 100L)).thenReturn(1L);

        service.index(100L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ElasticsearchChunkDocument>> docs = ArgumentCaptor.forClass(List.class);
        verify(elasticsearchKnowledgeClient).upsertStaged(docs.capture());
        verify(milvusKnowledgeClient, never()).upsertStaged(any(), any());
        assertEquals(1, docs.getValue().size());
        ElasticsearchChunkDocument doc = docs.getValue().getFirst();
        assertEquals("1_2_100_11", doc.id());
        assertEquals("9", doc.domainId());
        assertEquals(7L, doc.projectionVersion());
        assertEquals(3L, doc.annotationGeneration());
        verify(elasticsearchKnowledgeClient).countRevision(1L, 100L);
    }
}
