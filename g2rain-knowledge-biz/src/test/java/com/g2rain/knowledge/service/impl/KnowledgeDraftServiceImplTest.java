package com.g2rain.knowledge.service.impl;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.po.KnowledgeCategoryPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dto.KnowledgeCreateDto;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgeDefaultResourceService;
import com.g2rain.knowledge.service.KnowledgeSaveSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeDraftServiceImplTest {

    @Mock
    private KnowledgeItemDao knowledgeItemDao;
    @Mock
    private IdGenerator idGenerator;
    @Mock
    private KnowledgeAccessService knowledgeAccessService;
    @Mock
    private KnowledgeSaveSupport knowledgeSaveSupport;
    @Mock
    private KnowledgeDefaultResourceService knowledgeDefaultResourceService;
    @InjectMocks
    private KnowledgeDraftServiceImpl service;

    @Test
    void createKnowledgeDefaultsVisibilityToPrivate() {
        when(knowledgeAccessService.requireOrganId()).thenReturn(1L);
        when(knowledgeAccessService.requireUserId()).thenReturn(2L);
        when(idGenerator.generateId()).thenReturn(3L);
        KnowledgeDomainPo domain = new KnowledgeDomainPo();
        domain.setId(10L);
        KnowledgeCategoryPo category = new KnowledgeCategoryPo();
        category.setId(20L);
        when(knowledgeDefaultResourceService.ensureDefaultDomain(1L)).thenReturn(domain);
        when(knowledgeDefaultResourceService.ensureDefaultCategory(1L)).thenReturn(category);
        when(knowledgeItemDao.insert(any(KnowledgeItemPo.class))).thenReturn(1);

        KnowledgeCreateDto dto = new KnowledgeCreateDto();
        dto.setKnowledgeKey("imported_document");
        dto.setKnowledgeName("Imported document");
        dto.setKnowledgeType("DOCUMENT");
        dto.setTags(List.of());

        service.createKnowledge(dto);

        ArgumentCaptor<KnowledgeItemPo> itemCaptor = ArgumentCaptor.forClass(KnowledgeItemPo.class);
        verify(knowledgeItemDao).insert(itemCaptor.capture());
        assertEquals("PRIVATE", itemCaptor.getValue().getVisibility());
    }
}
