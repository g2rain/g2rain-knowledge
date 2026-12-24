package com.g2rain.knowledge.client.elasticsearch;

import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;

import java.util.List;
import java.util.Optional;

public interface ElasticsearchKnowledgeClient {

    void upsertStaged(List<ElasticsearchChunkDocument> documents);

    long countRevision(Long organId, Long revisionId);

    long countSearchableRevision(Long organId, Long knowledgeId, Long revisionId, String visibility);

    Optional<Long> maxProjectionVersion(Long organId, Long knowledgeId);

    Optional<Long> maxAnnotationGeneration(Long organId, Long revisionId);

    /**
     * Publish enablement with projection_version fence: stale lower versions cannot overwrite.
     */
    void enablePublishedRevision(Long organId, Long knowledgeId, Long revisionId,
                                 String visibility, long projectionVersion);

    void setSearchable(Long organId, Long knowledgeId, Long revisionId,
                       boolean searchable, long projectionVersion);

    List<RetrievalCandidate> searchLexical(Long organId, boolean includePublic, String query, int topK);

    /**
     * Lexical search with stable search_after cursor (score + chunk_id).
     */
    LexicalPage searchLexicalPage(Long organId, boolean includePublic, String query, int size, List<Object> searchAfter);

    List<RetrievalCandidate> searchVector(Long organId, boolean includePublic, float[] vector, int topK);

    record LexicalPage(List<RetrievalCandidate> hits, List<Object> nextSearchAfter, boolean hasMore) {
    }
}
