package com.g2rain.knowledge.service.impl;

import com.g2rain.knowledge.client.KnowledgeDependencyException;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.milvus.MilvusKnowledgeClient;
import com.g2rain.knowledge.client.milvus.MilvusProperties;
import com.g2rain.knowledge.client.model.EmbeddingClient;
import com.g2rain.knowledge.client.model.KnowledgeRerankClient;
import com.g2rain.knowledge.client.model.KnowledgeRerankProperties;
import com.g2rain.knowledge.client.retrieve.KnowledgeRetrieveProperties;
import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dto.KnowledgeRetrieveDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.ontology.OntologyQueryEnhancer;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgePublicEvidenceVerifier;
import com.g2rain.knowledge.vo.KnowledgeEvidenceVo;
import com.g2rain.knowledge.vo.KnowledgeRetrieveVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class KnowledgeRetrieveServiceImplEsTest {

    @Mock private KnowledgeAccessService knowledgeAccessService;
    @Mock private KnowledgePublicEvidenceVerifier knowledgePublicEvidenceVerifier;
    @Mock private EmbeddingClient embeddingClient;
    @Mock private KnowledgeRerankClient knowledgeRerankClient;
    @Mock private KnowledgeRerankProperties rerankProperties;
    @Mock private MilvusKnowledgeClient milvusKnowledgeClient;
    @Mock private MilvusProperties milvusProperties;
    @Mock private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Mock private ElasticsearchProperties elasticsearchProperties;
    @Mock private KnowledgeRetrieveProperties retrieveProperties;
    @Mock private KnowledgeDomainDao knowledgeDomainDao;
    @Mock private OntologyQueryEnhancer ontologyQueryEnhancer;
    @InjectMocks private KnowledgeRetrieveServiceImpl service;

    @BeforeEach
    void defaults() {
        when(knowledgeAccessService.requireOrganId()).thenReturn(1L);
        when(retrieveProperties.getTotalTimeoutMs()).thenReturn(8000L);
        when(retrieveProperties.getDefaultTopK()).thenReturn(5);
        when(retrieveProperties.getMaxTopK()).thenReturn(20);
        when(elasticsearchProperties.isEnabled()).thenReturn(true);
        when(rerankProperties.isEnabled()).thenReturn(false);
        when(knowledgeDomainDao.selectDefaultByOrganId(1L)).thenReturn(null);
        when(ontologyQueryEnhancer.enhanceOrOriginal(any(), any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void embeddingFailureDegradesToLexical() {
        when(elasticsearchKnowledgeClient.searchLexical(eq(1L), eq(false), eq("退款"), anyInt()))
            .thenReturn(List.of(new RetrievalCandidate(11L, 3.2f)));
        when(embeddingClient.embed(List.of("退款")))
            .thenThrow(new KnowledgeDependencyException("embedding", KnowledgeErrorCode.EMBEDDING_OPERATION_FAILED));
        KnowledgeEvidenceVo evidence = new KnowledgeEvidenceVo();
        evidence.setChunkId(11L);
        evidence.setScore(3.2f);
        when(knowledgePublicEvidenceVerifier.verifyCandidate(eq(1L), eq(false), any(RetrievalCandidate.class)))
            .thenReturn(Optional.of(evidence));

        KnowledgeRetrieveDto dto = new KnowledgeRetrieveDto();
        dto.setQuery("退款");
        KnowledgeRetrieveVo result = service.retrieve(dto);

        assertTrue(result.isAnswerable());
        assertEquals("LEXICAL", result.getRetrievalMode());
        assertTrue(result.isDegraded());
        assertEquals("EMBEDDING_UNAVAILABLE", result.getDegradationReason());
        assertEquals("LEXICAL", result.getScoreType());
        verify(milvusKnowledgeClient, never()).search(any(), anyLong(), anyBoolean(), any(), any(), any(), anyInt());
    }

    @Test
    void singleChannelWithNoEvidenceIsDependencyFailure() {
        when(elasticsearchKnowledgeClient.searchLexical(eq(1L), eq(false), eq("退款"), anyInt()))
            .thenReturn(List.of(new RetrievalCandidate(11L, 3.2f)));
        when(embeddingClient.embed(List.of("退款")))
            .thenThrow(new KnowledgeDependencyException("embedding", KnowledgeErrorCode.EMBEDDING_OPERATION_FAILED));
        when(knowledgePublicEvidenceVerifier.verifyCandidate(eq(1L), eq(false), any(RetrievalCandidate.class)))
            .thenReturn(Optional.empty());

        KnowledgeRetrieveDto dto = new KnowledgeRetrieveDto();
        dto.setQuery("退款");
        assertThrows(KnowledgeDependencyException.class, () -> service.retrieve(dto));
    }

    @Test
    void hybridBothChannelsOk() {
        when(elasticsearchKnowledgeClient.searchLexical(eq(1L), eq(false), eq("退款"), anyInt()))
            .thenReturn(List.of(new RetrievalCandidate(11L, 3.2f)));
        when(embeddingClient.embed(List.of("退款"))).thenReturn(List.of(new float[]{0.1f}));
        when(elasticsearchKnowledgeClient.searchVector(eq(1L), eq(false), any(), anyInt()))
            .thenReturn(List.of(new RetrievalCandidate(11L, 0.9f)));
        KnowledgeEvidenceVo evidence = new KnowledgeEvidenceVo();
        evidence.setChunkId(11L);
        when(knowledgePublicEvidenceVerifier.verifyCandidate(eq(1L), eq(false), any(RetrievalCandidate.class)))
            .thenReturn(Optional.of(evidence));

        KnowledgeRetrieveDto dto = new KnowledgeRetrieveDto();
        dto.setQuery("退款");
        KnowledgeRetrieveVo result = service.retrieve(dto);

        assertTrue(result.isAnswerable());
        assertEquals("HYBRID", result.getRetrievalMode());
        assertFalse(result.isDegraded());
        assertEquals("RRF", result.getScoreType());
    }
}
