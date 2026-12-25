package com.g2rain.knowledge.client.elasticsearch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.ErrorCause;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.CountResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.UpdateByQueryRequest;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.projection.ProjectionWriteGate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class RestElasticsearchKnowledgeClient implements ElasticsearchKnowledgeClient {

    private static final Logger log = LoggerFactory.getLogger(RestElasticsearchKnowledgeClient.class);

    private final ElasticsearchClient client;
    private final ElasticsearchProperties properties;

    public RestElasticsearchKnowledgeClient(ElasticsearchClient client, ElasticsearchProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public void upsertStaged(List<ElasticsearchChunkDocument> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        Long organId = Long.valueOf(documents.getFirst().organId());
        Long knowledgeId = Long.valueOf(documents.getFirst().knowledgeId());
        long incomingProjection = documents.getFirst().projectionVersion();
        Long storedProjection = maxProjectionVersion(organId, knowledgeId).orElse(0L);
        log.info("ES staged write: organId={}, knowledgeId={}, revisionId={}, writeAlias={}, documents={}, targetVersion={}, storedVersion={}",
            organId, knowledgeId, documents.getFirst().revisionId(), properties.getWriteAlias(), documents.size(),
            incomingProjection, storedProjection);
        if (ProjectionWriteGate.rejectStaleProjection(storedProjection, incomingProjection)) {
            throw new BusinessException(KnowledgeErrorCode.PROJECTION_VERSION_STALE);
        }
        List<BulkOperation> ops = new ArrayList<>(documents.size());
        for (ElasticsearchChunkDocument doc : documents) {
            ops.add(BulkOperation.of(op -> op.index(idx -> idx
                .index(properties.getWriteAlias())
                .id(doc.id())
                .document(toMap(doc)))));
        }
        try {
            BulkResponse response = client.bulk(BulkRequest.of(b -> b.operations(ops).refresh(co.elastic.clients.elasticsearch._types.Refresh.WaitFor)));
            log.info("ES bulk response: revisionId={}, tookMs={}, items={}, errors={}",
                documents.getFirst().revisionId(), response.took(), response.items().size(), response.errors());
            if (response.errors()) {
                response.items().stream().filter(item -> item.error() != null).limit(5).forEach(item ->
                    log.warn("ES bulk item failed: status={}, errorTypes={}", item.status(), errorTypes(item.error())));
                throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
            }
        } catch (ElasticsearchException exception) {
            log.warn("ES bulk rejected: httpStatus={}, errorTypes={}", exception.status(), errorTypes(exception.error()));
            throw exception;
        } catch (IOException exception) {
            log.warn("ES bulk transport failed: exceptionType={}", exception.getClass().getSimpleName());
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    @Override
    public long countRevision(Long organId, Long revisionId) {
        try {
            CountResponse response = client.count(c -> c
                .index(properties.getWriteAlias())
                .query(q -> q.bool(b -> b
                    .filter(f -> f.term(t -> t.field("organ_id").value(String.valueOf(organId))))
                    .filter(f -> f.term(t -> t.field("revision_id").value(String.valueOf(revisionId)))))));
            return response.count();
        } catch (IOException exception) {
            log.error("elasticsearch count failed");
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    @Override
    public long countSearchableRevision(Long organId, Long knowledgeId, Long revisionId, String visibility) {
        try {
            return client.count(c -> c.index(properties.getReadAlias()).query(q -> q.bool(b -> b
                .filter(f -> f.term(t -> t.field("organ_id").value(String.valueOf(organId))))
                .filter(f -> f.term(t -> t.field("knowledge_id").value(String.valueOf(knowledgeId))))
                .filter(f -> f.term(t -> t.field("revision_id").value(String.valueOf(revisionId))))
                .filter(f -> f.term(t -> t.field("searchable").value(true)))
                .filter(f -> f.term(t -> t.field("visibility").value(visibility)))))).count();
        } catch (IOException exception) {
            log.error("elasticsearch searchable revision count failed");
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    @Override
    public Optional<Long> maxProjectionVersion(Long organId, Long knowledgeId) {
        return maxLongField(organId, "knowledge_id", String.valueOf(knowledgeId), "projection_version");
    }

    @Override
    public Optional<Long> maxAnnotationGeneration(Long organId, Long revisionId) {
        return maxLongField(organId, "revision_id", String.valueOf(revisionId), "annotation_generation");
    }

    @Override
    public void enablePublishedRevision(Long organId, Long knowledgeId, Long revisionId,
                                        String visibility, long projectionVersion) {
        updateRevisionScalars(organId, knowledgeId, revisionId, true, visibility, projectionVersion);
    }

    @Override
    public void setSearchable(Long organId, Long knowledgeId, Long revisionId,
                              boolean searchable, long projectionVersion) {
        updateRevisionScalars(organId, knowledgeId, revisionId, searchable, null, projectionVersion);
    }

    @Override
    public List<RetrievalCandidate> searchLexical(Long organId, boolean includePublic, String query, int topK) {
        return searchLexicalPage(organId, includePublic, query, topK, null).hits();
    }

    @Override
    public LexicalPage searchLexicalPage(Long organId, boolean includePublic, String query, int size,
                                         List<Object> searchAfter) {
        try {
            SearchResponse<Map> response = client.search(s -> {
                var builder = s.index(properties.getReadAlias())
                    .size(size)
                    .sort(so -> so.score(sc -> sc.order(co.elastic.clients.elasticsearch._types.SortOrder.Desc)))
                    .sort(so -> so.field(f -> f.field("chunk_id").order(co.elastic.clients.elasticsearch._types.SortOrder.Asc)))
                    .query(q -> q.bool(b -> b
                        .must(m -> m.multiMatch(mm -> mm
                            .query(query)
                            .fields("title^2", "title_path", "content", "exact_terms")))
                        .filter(scopeFilters(organId, includePublic))));
                if (searchAfter != null && !searchAfter.isEmpty()) {
                    builder.searchAfter(searchAfter.stream()
                        .map(RestElasticsearchKnowledgeClient::toFieldValue)
                        .toList());
                }
                return builder;
            }, Map.class);
            List<Hit<Map>> hits = response.hits().hits();
            List<RetrievalCandidate> candidates = toCandidates(response);
            List<Object> next = List.of();
            if (!hits.isEmpty()) {
                Hit<Map> last = hits.getLast();
                if (last.sort() != null && !last.sort().isEmpty()) {
                    next = last.sort().stream()
                        .map(RestElasticsearchKnowledgeClient::fromFieldValue)
                        .toList();
                }
            }
            boolean hasMore = hits.size() >= size && !next.isEmpty();
            return new LexicalPage(candidates, next, hasMore);
        } catch (IOException exception) {
            log.error("elasticsearch lexical search failed");
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    @Override
    public List<RetrievalCandidate> searchVector(Long organId, boolean includePublic, float[] vector, int topK) {
        List<Float> queryVector = new ArrayList<>(vector.length);
        for (float value : vector) {
            queryVector.add(value);
        }
        try {
            SearchResponse<Map> response = client.search(s -> s
                    .index(properties.getReadAlias())
                    .size(topK)
                    .knn(k -> k
                        .field("content_vector")
                        .queryVector(queryVector)
                        .k(topK)
                        .numCandidates(Math.max(topK * 10, topK))
                        .filter(f -> f.bool(b -> b.filter(scopeFilters(organId, includePublic))))),
                Map.class);
            return toCandidates(response);
        } catch (IOException exception) {
            log.error("elasticsearch vector search failed");
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    private void updateRevisionScalars(Long organId, Long knowledgeId, Long revisionId,
                                       boolean searchable, String visibility, long projectionVersion) {
        // 脚本门禁：已存在更高 projection_version 则 noop，避免迟到旧任务覆盖撤权/下线。
        String script = """
            if (ctx._source.projection_version != null && ctx._source.projection_version > params.projectionVersion) {
              ctx.op = 'noop';
            } else {
              ctx._source.searchable = params.searchable;
              ctx._source.projection_version = params.projectionVersion;
              if (params.visibility != null) { ctx._source.visibility = params.visibility; }
            }
            """;
        Map<String, co.elastic.clients.json.JsonData> params = new HashMap<>();
        params.put("searchable", co.elastic.clients.json.JsonData.of(searchable));
        params.put("projectionVersion", co.elastic.clients.json.JsonData.of(projectionVersion));
        params.put("visibility", co.elastic.clients.json.JsonData.of(visibility));
        log.info("ES revision update: organId={}, knowledgeId={}, revisionId={}, writeAlias={}, searchable={}, visibility={}, targetVersion={}",
            organId, knowledgeId, revisionId, properties.getWriteAlias(), searchable, visibility, projectionVersion);
        try {
            var response = client.updateByQuery(UpdateByQueryRequest.of(u -> u
                .index(properties.getWriteAlias())
                .query(q -> q.bool(b -> b
                    .filter(f -> f.term(t -> t.field("organ_id").value(String.valueOf(organId))))
                    .filter(f -> f.term(t -> t.field("knowledge_id").value(String.valueOf(knowledgeId))))
                    .filter(f -> f.term(t -> t.field("revision_id").value(String.valueOf(revisionId))))))
                .script(sc -> sc.lang("painless").source(script).params(params))
                .refresh(true)));
            log.info("ES revision update result: revisionId={}, total={}, updated={}, noops={}, conflicts={}, batches={}, timedOut={}, failures={}",
                revisionId, response.total(), response.updated(), response.noops(), response.versionConflicts(),
                response.batches(), response.timedOut(), response.failures().size());
            if (Boolean.TRUE.equals(response.timedOut()) || !response.failures().isEmpty()) {
                response.failures().stream().limit(5).forEach(failure ->
                    log.warn("ES revision update item failed: revisionId={}, status={}, errorTypes={}",
                        revisionId, failure.status(), errorTypes(failure.cause())));
                throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
            }
        } catch (ElasticsearchException exception) {
            log.warn("ES revision update rejected: revisionId={}, httpStatus={}, errorTypes={}",
                revisionId, exception.status(), errorTypes(exception.error()));
            throw exception;
        } catch (IOException exception) {
            log.warn("ES revision update transport failed: revisionId={}, exceptionType={}",
                revisionId, exception.getClass().getSimpleName());
            throw new BusinessException(KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }

    private static List<String> errorTypes(ErrorCause cause) {
        List<String> types = new ArrayList<>();
        for (int depth = 0; cause != null && depth < 6; depth++, cause = cause.causedBy()) {
            types.add(cause.type());
            cause.rootCause().stream().limit(3).map(ErrorCause::type).forEach(types::add);
        }
        return types;
    }

    private static FieldValue toFieldValue(Object value) {
        if (value == null) {
            return FieldValue.NULL;
        }
        if (value instanceof FieldValue fieldValue) {
            return fieldValue;
        }
        if (value instanceof Boolean bool) {
            return FieldValue.of(bool);
        }
        if (value instanceof Double || value instanceof Float) {
            return FieldValue.of(((Number) value).doubleValue());
        }
        if (value instanceof Number number) {
            return FieldValue.of(number.longValue());
        }
        return FieldValue.of(String.valueOf(value));
    }

    private static Object fromFieldValue(FieldValue value) {
        if (value == null || value.isNull()) {
            return null;
        }
        return switch (value._kind()) {
            case Double -> value.doubleValue();
            case Long -> value.longValue();
            case Boolean -> value.booleanValue();
            case String -> value.stringValue();
            case Null -> null;
            default -> value._get();
        };
    }

    private static List<Query> scopeFilters(Long organId, boolean includePublic) {
        List<Query> filters = new ArrayList<>();
        filters.add(Query.of(q -> q.term(t -> t.field("searchable").value(true))));
        if (includePublic) {
            filters.add(Query.of(q -> q.bool(b -> b
                .should(s -> s.term(t -> t.field("organ_id").value(String.valueOf(organId))))
                .should(s -> s.term(t -> t.field("visibility").value("PUBLIC")))
                .minimumShouldMatch("1"))));
        } else {
            filters.add(Query.of(q -> q.term(t -> t.field("organ_id").value(String.valueOf(organId)))));
        }
        return filters;
    }

    private static List<RetrievalCandidate> toCandidates(SearchResponse<Map> response) {
        List<RetrievalCandidate> candidates = new ArrayList<>();
        for (Hit<Map> hit : response.hits().hits()) {
            if (hit.source() == null) {
                continue;
            }
            Object chunkId = hit.source().get("chunk_id");
            if (chunkId == null) {
                continue;
            }
            Float score = hit.score() == null ? null : hit.score().floatValue();
            candidates.add(new RetrievalCandidate(Long.valueOf(String.valueOf(chunkId)), score));
        }
        return candidates;
    }

    private Optional<Long> maxLongField(Long organId, String idField, String idValue, String metricField) {
        try {
            SearchResponse<Map> response = client.search(s -> s
                    .index(properties.getWriteAlias())
                    .size(1)
                    .sort(so -> so.field(f -> f.field(metricField).order(co.elastic.clients.elasticsearch._types.SortOrder.Desc)))
                    .query(q -> q.bool(b -> b
                        .filter(f -> f.term(t -> t.field("organ_id").value(FieldValue.of(String.valueOf(organId)))))
                        .filter(f -> f.term(t -> t.field(idField).value(FieldValue.of(idValue)))))),
                Map.class);
            List<Hit<Map>> hits = response.hits().hits();
            if (hits.isEmpty() || hits.getFirst().source() == null) {
                return Optional.empty();
            }
            Object value = hits.getFirst().source().get(metricField);
            if (value instanceof Number number) {
                return Optional.of(number.longValue());
            }
            return Optional.empty();
        } catch (IOException exception) {
            log.warn("elasticsearch max {} lookup failed", metricField);
            return Optional.empty();
        }
    }

    private static Map<String, Object> toMap(ElasticsearchChunkDocument doc) {
        Map<String, Object> map = new HashMap<>();
        map.put("organ_id", doc.organId());
        map.put("knowledge_id", doc.knowledgeId());
        map.put("revision_id", doc.revisionId());
        map.put("chunk_id", doc.chunkId());
        map.put("domain_id", doc.domainId());
        map.put("visibility", doc.visibility());
        map.put("source_type", doc.sourceType());
        map.put("embedding_profile", doc.embeddingProfile());
        map.put("searchable", doc.searchable());
        map.put("title", doc.title());
        map.put("title_path", doc.titlePath());
        map.put("content", doc.content());
        map.put("exact_terms", doc.exactTerms() == null ? List.of() : doc.exactTerms());
        map.put("content_vector", doc.contentVector());
        map.put("page_start", doc.pageStart());
        map.put("page_end", doc.pageEnd());
        map.put("content_sha256", doc.contentSha256());
        map.put("projection_version", doc.projectionVersion());
        map.put("binding_generation", doc.bindingGeneration());
        map.put("ontology_code", doc.ontologyCode());
        map.put("ontology_version", doc.ontologyVersion());
        map.put("annotation_generation", doc.annotationGeneration());
        map.put("concept_codes", doc.conceptCodes() == null ? List.of() : doc.conceptCodes());
        map.put("action_codes", doc.actionCodes() == null ? List.of() : doc.actionCodes());
        map.put("entity_codes", doc.entityCodes() == null ? List.of() : doc.entityCodes());
        map.put("annotation_status", doc.annotationStatus());
        return map;
    }
}
