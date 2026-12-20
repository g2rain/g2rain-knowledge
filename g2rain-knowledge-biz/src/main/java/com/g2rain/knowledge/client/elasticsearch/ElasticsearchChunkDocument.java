package com.g2rain.knowledge.client.elasticsearch;

import java.util.List;

/** ES 投影文档，字段对齐 deploy knowledge-index-v1.json。 */
public record ElasticsearchChunkDocument(
    String id,
    String organId,
    String knowledgeId,
    String revisionId,
    String chunkId,
    String domainId,
    String visibility,
    String sourceType,
    String embeddingProfile,
    boolean searchable,
    String title,
    String titlePath,
    String content,
    List<String> exactTerms,
    float[] contentVector,
    Integer pageStart,
    Integer pageEnd,
    String contentSha256,
    long projectionVersion,
    Long bindingGeneration,
    String ontologyCode,
    String ontologyVersion,
    Long annotationGeneration,
    List<String> conceptCodes,
    List<String> actionCodes,
    List<String> entityCodes,
    String annotationStatus
) {
}
