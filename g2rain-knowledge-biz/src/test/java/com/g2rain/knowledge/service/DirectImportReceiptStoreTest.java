package com.g2rain.knowledge.service;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.knowledge.dao.KnowledgeDirectImportReceiptDao;
import com.g2rain.knowledge.dao.po.KnowledgeDirectImportReceiptPo;
import com.g2rain.knowledge.vo.KnowledgeImportItemVo;
import com.g2rain.knowledge.vo.KnowledgeImportResultVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DirectImportReceiptStoreTest {

    @Mock private KnowledgeDirectImportReceiptDao knowledgeDirectImportReceiptDao;
    @Mock private IdGenerator idGenerator;
    @InjectMocks private DirectImportReceiptStore store;

    @BeforeEach
    void setUp() {
        store.setIdGenerator(idGenerator);
    }

    @Test
    void claimAcquiresThenCompletePersistsResult() {
        when(knowledgeDirectImportReceiptDao.selectByKey(1L, "req-1")).thenReturn(null);
        when(idGenerator.generateId()).thenReturn(99L);
        when(knowledgeDirectImportReceiptDao.insert(any())).thenReturn(1);
        when(knowledgeDirectImportReceiptDao.complete(eq(99L), eq(0), eq("COMPLETED"), any())).thenReturn(1);

        DirectImportReceiptStore.Claim claim = store.claim(1L, "req-1");
        assertTrue(claim.acquired());
        assertEquals(99L, claim.receiptId());

        KnowledgeImportResultVo result = new KnowledgeImportResultVo();
        KnowledgeImportItemVo item = new KnowledgeImportItemVo();
        item.setKnowledgeKey("doc_1");
        item.setItemStatus("SUCCESS");
        result.getItems().add(item);
        result.setSuccessCount(1);
        store.complete(claim.receiptId(), claim.version(), result);

        ArgumentCaptor<KnowledgeDirectImportReceiptPo> insertCaptor =
            ArgumentCaptor.forClass(KnowledgeDirectImportReceiptPo.class);
        verify(knowledgeDirectImportReceiptDao).insert(insertCaptor.capture());
        assertEquals("CLAIMED", insertCaptor.getValue().getReceiptStatus());
        verify(knowledgeDirectImportReceiptDao).complete(eq(99L), eq(0), eq("COMPLETED"), any());
    }

    @Test
    void claimReplaysCompletedReceipt() {
        KnowledgeDirectImportReceiptPo existing = new KnowledgeDirectImportReceiptPo();
        existing.setReceiptStatus("COMPLETED");
        existing.setResultJson("{\"successCount\":1,\"skippedCount\":0,\"failedCount\":0,\"items\":[{\"knowledgeKey\":\"doc_1\"}]}");
        when(knowledgeDirectImportReceiptDao.selectByKey(1L, "req-1")).thenReturn(existing);

        DirectImportReceiptStore.Claim claim = store.claim(1L, "req-1");
        assertFalse(claim.acquired());
        assertNotNull(claim.replay());
        assertEquals(1, claim.replay().getSuccessCount());
        assertEquals("doc_1", claim.replay().getItems().getFirst().getKnowledgeKey());
    }
}
