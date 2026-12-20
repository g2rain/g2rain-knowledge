package com.g2rain.knowledge.service.impl;

import com.g2rain.knowledge.client.elasticsearch.*;
import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;
import com.g2rain.knowledge.dto.KnowledgeSearchDto;
import com.g2rain.knowledge.service.*;
import com.g2rain.knowledge.vo.KnowledgeEvidenceVo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KnowledgeSearchPaginationTest {
    @Mock KnowledgeAccessService access;
    @Mock KnowledgePublicEvidenceVerifier verifier;
    @Mock ElasticsearchKnowledgeClient client;
    @Mock ElasticsearchProperties properties;
    @InjectMocks KnowledgeSearchServiceImpl service;

    @Test void returnsRemainingTopicsFromFinalSlice() {
        when(access.requireOrganId()).thenReturn(1L);
        when(properties.isEnabled()).thenReturn(true);
        var hits = List.of(new RetrievalCandidate(1L, 1f), new RetrievalCandidate(2L, 1f));
        when(client.searchLexicalPage(eq(1L), eq(false), eq("q"), anyInt(), isNull()))
            .thenReturn(new ElasticsearchKnowledgeClient.LexicalPage(hits, List.of(2L), false));
        for (var hit : hits) {
            var evidence = new KnowledgeEvidenceVo();
            evidence.setKnowledgeId(hit.chunkId());
            when(verifier.verifyCandidate(1L, false, hit)).thenReturn(Optional.of(evidence));
        }
        var dto = new KnowledgeSearchDto();
        dto.setQuery("q");
        dto.setPageSize(1);
        var first = service.search(dto);
        assertEquals(1L, first.getItems().getFirst().getKnowledgeId());
        dto.setCursor(first.getNextCursor());
        var second = service.search(dto);
        assertEquals(2L, second.getItems().getFirst().getKnowledgeId());
        assertNull(second.getNextCursor());
    }
}
