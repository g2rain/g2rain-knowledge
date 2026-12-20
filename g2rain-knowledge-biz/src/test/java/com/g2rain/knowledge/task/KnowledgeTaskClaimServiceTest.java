package com.g2rain.knowledge.task;

import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeTaskClaimServiceTest {

    @Mock
    private KnowledgeTaskDao knowledgeTaskDao;
    @InjectMocks
    private KnowledgeTaskClaimService claimService;

    @BeforeEach
    void quotas() {
        TaskClaimQuotas quotas = new TaskClaimQuotas();
        quotas.setProjection(2);
        quotas.setProcess(1);
        quotas.setAnnotation(1);
        // InjectMocks 不会注入普通字段配额，手动替换
        try {
            var field = KnowledgeTaskClaimService.class.getDeclaredField("taskClaimQuotas");
            field.setAccessible(true);
            field.set(claimService, quotas);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void claimsProjectionBeforeAnnotationWhenBothPending() {
        when(knowledgeTaskDao.selectClaimCandidates(eq(1L), eq("SYNC"), eq("PROJECTION"), any(), eq(2)))
            .thenReturn(List.of(task(101L, "SYNC", "PROJECTION")));
        when(knowledgeTaskDao.selectClaimCandidates(eq(1L), eq("PROCESS"), isNull(), any(), eq(1)))
            .thenReturn(List.of());
        when(knowledgeTaskDao.selectClaimCandidates(eq(1L), eq("SYNC"), eq("ANNOTATION"), any(), eq(1)))
            .thenReturn(List.of(task(202L, "SYNC", "ANNOTATION")));
        when(knowledgeTaskDao.claim(eq(1L), eq(101L), eq(0), any(), any(), any())).thenReturn(1);
        when(knowledgeTaskDao.claim(eq(1L), eq(202L), eq(0), any(), any(), any())).thenReturn(1);
        when(knowledgeTaskDao.selectByIdWithoutIsolation(101L)).thenReturn(leased(101L, 3L));
        when(knowledgeTaskDao.selectByIdWithoutIsolation(202L)).thenReturn(leased(202L, 1L));

        List<TaskLease> leases = claimService.claimBatch(1L, "w1", Duration.ofMinutes(5));

        assertEquals(2, leases.size());
        assertEquals(101L, leases.get(0).taskId());
        assertEquals(3L, leases.get(0).generation());
        verify(knowledgeTaskDao).selectClaimCandidates(eq(1L), eq("SYNC"), eq("PROJECTION"), any(), eq(2));
    }

    @Test
    void completeRequiresMatchingLeaseGeneration() {
        TaskLease lease = new TaskLease(9L, 1L, 8L, "PROCESS", null, "w1", 7L, LocalDateTime.now());
        when(knowledgeTaskDao.complete(eq(1L), eq(9L), eq("w1"), eq(7L), eq(3), any())).thenReturn(1);
        assertTrue(claimService.complete(lease, 3));
        verify(knowledgeTaskDao).complete(eq(1L), eq(9L), eq("w1"), eq(7L), eq(3), any());
        verify(knowledgeTaskDao, never()).complete(eq(1L), eq(9L), eq("w1"), eq(6L), anyInt(), any());
    }

    private static KnowledgeTaskPo task(Long id, String type, String syncType) {
        KnowledgeTaskPo po = new KnowledgeTaskPo();
        po.setId(id);
        po.setOrganId(1L);
        po.setVersion(0);
        po.setTaskType(type);
        po.setSyncType(syncType);
        return po;
    }

    private static KnowledgeTaskPo leased(Long id, long generation) {
        KnowledgeTaskPo po = task(id, "SYNC", "PROJECTION");
        po.setLeaseOwner("w1");
        po.setLeaseGeneration(generation);
        po.setVersion(1);
        return po;
    }
}
