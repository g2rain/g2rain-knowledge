package com.g2rain.knowledge.ontology;

import com.g2rain.knowledge.client.ontology.OntologySemanticClient;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OntologyQueryEnhancerTest {

    @Test
    void ontologyFailureKeepsOriginalQuery() {
        OntologyTermProvider provider = mock(OntologyTermProvider.class);
        OntologySemanticClient client = mock(OntologySemanticClient.class);
        when(provider.snapshot(any())).thenThrow(new RuntimeException("boom"));
        OntologyQueryEnhancer enhancer = new OntologyQueryEnhancer(provider, client);

        KnowledgeDomainPo domain = new KnowledgeDomainPo();
        domain.setId(1L);
        domain.setOrganId(9L);
        domain.setOntologyCode("cms");
        domain.setBindingGeneration(2L);
        domain.setLang("zh-CN");

        assertEquals("如何删除栏目", enhancer.enhanceOrOriginal("如何删除栏目", domain));
    }

    @Test
    void emptySnapshotKeepsOriginalQuery() {
        OntologyTermProvider provider = mock(OntologyTermProvider.class);
        OntologySemanticClient client = mock(OntologySemanticClient.class);
        when(provider.snapshot(any())).thenReturn(Optional.empty());
        OntologyQueryEnhancer enhancer = new OntologyQueryEnhancer(provider, client);

        KnowledgeDomainPo domain = new KnowledgeDomainPo();
        domain.setId(1L);
        domain.setOntologyCode("cms");

        assertEquals("退款多久到账", enhancer.enhanceOrOriginal("退款多久到账", domain));
    }

    @Test
    void controlledMatcherLongestFirst() {
        OntologyTermSnapshot snapshot = new OntologyTermSnapshot(
            new OntologyTermSnapshotKey(1L, 2L, 1L, 1L, "cms", 1, "zh-CN"),
            "checksum",
            List.of(new OntologyTerm("ArticleCategory", "CONCEPT", "文章分类", List.of("分类")))
        );
        List<String> mentions = ControlledOntologyTermMatcher.extract(snapshot, "启用中的文章分类怎么删");
        assertEquals(List.of("文章分类"), mentions);
    }
}
