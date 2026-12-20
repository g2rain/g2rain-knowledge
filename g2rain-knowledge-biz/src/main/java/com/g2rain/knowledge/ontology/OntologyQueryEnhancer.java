package com.g2rain.knowledge.ontology;

import com.g2rain.knowledge.client.ontology.OntologySemanticClient;
import com.g2rain.knowledge.client.ontology.ResolvedMention;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 查询侧受控增强：失败时返回原查询，不阻断基础混合检索。
 */
@Component
public class OntologyQueryEnhancer {

    private static final Logger log = LoggerFactory.getLogger(OntologyQueryEnhancer.class);

    private final OntologyTermProvider ontologyTermProvider;
    private final OntologySemanticClient ontologySemanticClient;

    public OntologyQueryEnhancer(OntologyTermProvider ontologyTermProvider,
                                 OntologySemanticClient ontologySemanticClient) {
        this.ontologyTermProvider = ontologyTermProvider;
        this.ontologySemanticClient = ontologySemanticClient;
    }

    public String enhanceOrOriginal(String query, KnowledgeDomainPo domain) {
        if (query == null || query.isBlank() || domain == null
            || domain.getOntologyCode() == null || domain.getOntologyCode().isBlank()) {
            return query;
        }
        try {
            OntologyTermSnapshotKey key = new OntologyTermSnapshotKey(
                domain.getOrganId(),
                domain.getId(),
                domain.getBindingGeneration(),
                domain.getOntologyOrganId(),
                domain.getOntologyCode(),
                null,
                domain.getLang() == null ? "zh-CN" : domain.getLang()
            );
            Optional<OntologyTermSnapshot> snapshot = ontologyTermProvider.snapshot(key);
            if (snapshot.isEmpty() || snapshot.get().isEmpty()) {
                return query;
            }
            List<String> mentions = ontologyTermProvider.extractMentions(snapshot.get(), query);
            if (mentions.isEmpty()) {
                return query;
            }
            List<ResolvedMention> resolved = ontologySemanticClient.resolve(
                domain.getOntologyOrganId(), domain.getOntologyCode(), key.lang(), mentions);
            if (resolved.isEmpty()) {
                return query;
            }
            Set<String> extras = new LinkedHashSet<>();
            for (ResolvedMention hit : resolved) {
                if (hit.preferredName() != null && !hit.preferredName().isBlank()) {
                    extras.add(hit.preferredName().trim());
                }
            }
            if (extras.isEmpty()) {
                return query;
            }
            List<String> parts = new ArrayList<>();
            parts.add(query.trim());
            parts.addAll(extras);
            return String.join(" ", parts);
        } catch (RuntimeException exception) {
            log.warn("ontology query enhance degraded: domainId={}, reason={}", domain.getId(), exception.toString());
            return query;
        }
    }
}
