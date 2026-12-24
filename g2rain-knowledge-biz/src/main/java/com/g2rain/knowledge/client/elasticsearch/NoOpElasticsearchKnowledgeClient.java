package com.g2rain.knowledge.client.elasticsearch;

import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;

import java.util.List;
import java.util.Optional;

/** ES 未启用时的空实现，避免误写。 */
public class NoOpElasticsearchKnowledgeClient implements ElasticsearchKnowledgeClient {

    @Override
    public void upsertStaged(List<ElasticsearchChunkDocument> documents) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }

    @Override
    public long countRevision(Long organId, Long revisionId) {
        return 0L;
    }

    @Override
    public long countSearchableRevision(Long organId, Long knowledgeId, Long revisionId, String visibility) {
        return 0;
    }

    @Override
    public Optional<Long> maxProjectionVersion(Long organId, Long knowledgeId) {
        return Optional.empty();
    }

    @Override
    public Optional<Long> maxAnnotationGeneration(Long organId, Long revisionId) {
        return Optional.empty();
    }

    @Override
    public void enablePublishedRevision(Long organId, Long knowledgeId, Long revisionId,
                                        String visibility, long projectionVersion) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }

    @Override
    public void setSearchable(Long organId, Long knowledgeId, Long revisionId,
                              boolean searchable, long projectionVersion) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }

    @Override
    public List<RetrievalCandidate> searchLexical(Long organId, boolean includePublic, String query, int topK) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }

    @Override
    public LexicalPage searchLexicalPage(Long organId, boolean includePublic, String query, int size,
                                         List<Object> searchAfter) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }

    @Override
    public List<RetrievalCandidate> searchVector(Long organId, boolean includePublic, float[] vector, int topK) {
        throw new IllegalStateException("Elasticsearch is disabled");
    }
}
