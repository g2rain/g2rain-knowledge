package com.g2rain.knowledge.service.impl;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.knowledge.client.ontology.OntologySemanticClient;
import com.g2rain.knowledge.client.storage.KnowledgeStorageClient;
import com.g2rain.knowledge.dao.KnowledgeAnnotationBatchDao;
import com.g2rain.knowledge.dao.KnowledgeAnnotationItemDao;
import com.g2rain.knowledge.dao.KnowledgeChunkDao;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.KnowledgeRevisionDao;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationBatchPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeRevisionPo;
import com.g2rain.knowledge.ontology.OntologyTermProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeAnnotationServiceImplTest {

    @Mock private KnowledgeRevisionDao knowledgeRevisionDao;
    @Mock private KnowledgeItemDao knowledgeItemDao;
    @Mock private KnowledgeDomainDao knowledgeDomainDao;
    @Mock private KnowledgeAnnotationBatchDao knowledgeAnnotationBatchDao;
    @Mock private KnowledgeAnnotationItemDao knowledgeAnnotationItemDao;
    @Mock private KnowledgeChunkDao knowledgeChunkDao;
    @Mock private KnowledgeStorageClient knowledgeStorageClient;
    @Mock private OntologyTermProvider ontologyTermProvider;
    @Mock private OntologySemanticClient ontologySemanticClient;
    @Mock private IdGenerator idGenerator;
    @InjectMocks private KnowledgeAnnotationServiceImpl service;

    @Test
    void missingTermSnapshotCreatesPendingBatchWithoutFailing() {
        KnowledgeRevisionPo revision = new KnowledgeRevisionPo();
        revision.setId(100L);
        revision.setOrganId(1L);
        revision.setKnowledgeId(2L);
        revision.setAnnotationGeneration(3L);
        KnowledgeItemPo item = new KnowledgeItemPo();
        item.setId(2L);
        item.setDomainId(9L);
        KnowledgeDomainPo domain = new KnowledgeDomainPo();
        domain.setId(9L);
        domain.setOntologyCode("cms");
        domain.setOntologyOrganId(1L);
        domain.setBindingGeneration(2L);
        domain.setLang("zh-CN");
        domain.setDomainName("默认领域");

        when(knowledgeRevisionDao.selectById(100L)).thenReturn(revision);
        when(knowledgeItemDao.selectById(2L)).thenReturn(item);
        when(knowledgeDomainDao.selectById(9L)).thenReturn(domain);
        when(knowledgeAnnotationBatchDao.selectList(any())).thenReturn(List.of());
        when(ontologyTermProvider.snapshot(any())).thenReturn(Optional.empty());
        when(idGenerator.generateId()).thenReturn(77L);

        KnowledgeAnnotationBatchPo batch = service.annotateOrDefer(100L);

        assertEquals("PENDING", batch.getBatchStatus());
        assertEquals("TERM_SNAPSHOT_UNAVAILABLE", batch.getErrorSummary());
        ArgumentCaptor<KnowledgeAnnotationBatchPo> captor = ArgumentCaptor.forClass(KnowledgeAnnotationBatchPo.class);
        verify(knowledgeAnnotationBatchDao).insert(captor.capture());
        assertEquals(77L, captor.getValue().getId());
        assertTrue(service.isOntologyMode(9L));
    }
}
