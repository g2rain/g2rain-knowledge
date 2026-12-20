package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.knowledge.dao.KnowledgeCategoryDao;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.po.KnowledgeCategoryPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeDefaultResourceServiceImplTest {

    @Mock
    private KnowledgeDomainDao knowledgeDomainDao;
    @Mock
    private KnowledgeCategoryDao knowledgeCategoryDao;
    @Mock
    private IdGenerator idGenerator;
    @InjectMocks
    private KnowledgeDefaultResourceServiceImpl service;

    @Test
    void ensureDefaultDomainReturnsExisting() {
        KnowledgeDomainPo existing = new KnowledgeDomainPo();
        existing.setId(11L);
        when(knowledgeDomainDao.selectDefaultByOrganId(1L)).thenReturn(existing);

        assertEquals(11L, service.ensureDefaultDomain(1L).getId());
        verify(knowledgeDomainDao, never()).insert(any());
    }

    @Test
    void ensureDefaultDomainRecoversFromUniqueConflict() {
        when(knowledgeDomainDao.selectDefaultByOrganId(1L)).thenReturn(null)
            .thenReturn(domain(99L));
        when(idGenerator.generateId()).thenReturn(5L);
        when(knowledgeDomainDao.insert(any())).thenThrow(new DuplicateKeyException("uk"));

        assertEquals(99L, service.ensureDefaultDomain(1L).getId());
        verify(knowledgeDomainDao, times(2)).selectDefaultByOrganId(1L);
    }

    @Test
    void defaultCategoryIsImmutable() {
        KnowledgeCategoryPo category = new KnowledgeCategoryPo();
        category.setIsDefault(true);
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.assertMutableCategory(category));
        assertEquals(KnowledgeErrorCode.DEFAULT_RESOURCE_IMMUTABLE.code(), ex.getErrorCode());
    }

    private static KnowledgeDomainPo domain(Long id) {
        KnowledgeDomainPo po = new KnowledgeDomainPo();
        po.setId(id);
        po.setIsDefault(true);
        return po;
    }
}
