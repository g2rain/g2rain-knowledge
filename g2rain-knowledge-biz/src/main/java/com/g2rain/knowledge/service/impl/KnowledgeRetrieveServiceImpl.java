package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.ErrorCode;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.knowledge.client.Deadline;
import com.g2rain.knowledge.client.KnowledgeDependencyException;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.milvus.MilvusKnowledgeClient;
import com.g2rain.knowledge.client.milvus.MilvusProperties;
import com.g2rain.knowledge.client.milvus.MilvusSearchCandidate;
import com.g2rain.knowledge.client.model.EmbeddingClient;
import com.g2rain.knowledge.client.model.KnowledgeRerankClient;
import com.g2rain.knowledge.client.model.KnowledgeRerankProperties;
import com.g2rain.knowledge.client.model.RerankScore;
import com.g2rain.knowledge.client.retrieve.KnowledgeRetrieveProperties;
import com.g2rain.knowledge.client.retrieve.ReciprocalRankFusion;
import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.domain.KnowledgeTagRequestGuard;
import com.g2rain.knowledge.dto.KnowledgeRetrieveDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.ontology.OntologyQueryEnhancer;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgePublicEvidenceVerifier;
import com.g2rain.knowledge.service.KnowledgeRetrieveService;
import com.g2rain.knowledge.vo.KnowledgeEvidenceVo;
import com.g2rain.knowledge.vo.KnowledgeRetrieveVo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Retrieves candidates from ES (hybrid) or Milvus, then MySQL-verifies evidence. */
@Service
public class KnowledgeRetrieveServiceImpl implements KnowledgeRetrieveService {
    private static final Set<String> DEPENDENCY_CODES = Set.of(
        KnowledgeErrorCode.EMBEDDING_NOT_CONFIGURED.code(),
        KnowledgeErrorCode.EMBEDDING_OPERATION_FAILED.code(),
        KnowledgeErrorCode.EMBEDDING_INVALID_RESPONSE.code(),
        KnowledgeErrorCode.MILVUS_OPERATION_FAILED.code(),
        KnowledgeErrorCode.MILVUS_INVALID_RESPONSE.code(),
        KnowledgeErrorCode.RERANK_NOT_CONFIGURED.code(),
        KnowledgeErrorCode.RERANK_OPERATION_FAILED.code(),
        KnowledgeErrorCode.RERANK_INVALID_RESPONSE.code(),
        KnowledgeErrorCode.STORAGE_NOT_CONFIGURED.code(),
        KnowledgeErrorCode.STORAGE_OPERATION_FAILED.code(),
        KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE.code(),
        KnowledgeErrorCode.RETRIEVE_DEADLINE_EXCEEDED.code()
    );

    @Resource private KnowledgeAccessService knowledgeAccessService;
    @Resource private KnowledgePublicEvidenceVerifier knowledgePublicEvidenceVerifier;
    @Resource private EmbeddingClient embeddingClient;
    @Resource private KnowledgeRerankClient knowledgeRerankClient;
    @Resource private KnowledgeRerankProperties rerankProperties;
    @Resource private MilvusKnowledgeClient milvusKnowledgeClient;
    @Resource private MilvusProperties milvusProperties;
    @Resource private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Resource private ElasticsearchProperties elasticsearchProperties;
    @Resource private KnowledgeRetrieveProperties retrieveProperties;
    @Resource private KnowledgeDomainDao knowledgeDomainDao;
    @Resource private OntologyQueryEnhancer ontologyQueryEnhancer;

    @Override
    public KnowledgeRetrieveVo retrieve(KnowledgeRetrieveDto dto) {
        Deadline deadline = Deadline.afterMillis(retrieveProperties.getTotalTimeoutMs());
        Long organId = knowledgeAccessService.requireOrganId();
        boolean includePublic = Boolean.TRUE.equals(dto.getIncludePublic());
        String query = dto.getQuery().trim();
        int topK = topK(dto.getTopK());
        KnowledgeTagRequestGuard.rejectNonEmptyFilters(dto.getAllTagCodes(), dto.getAnyTagCodes());
        // 本体增强失败不阻断：回退原查询
        KnowledgeDomainPo defaultDomain = knowledgeDomainDao.selectDefaultByOrganId(organId);
        query = ontologyQueryEnhancer.enhanceOrOriginal(query, defaultDomain);

        if (elasticsearchProperties.isEnabled()) {
            return retrieveElasticsearch(deadline, organId, includePublic, query, topK);
        }
        return retrieveMilvus(deadline, organId, includePublic, query, topK);
    }

    private KnowledgeRetrieveVo retrieveElasticsearch(Deadline deadline, Long organId, boolean includePublic,
                                                      String query, int topK) {
        int candidateLimit = Math.min(retrieveProperties.getMaxTopK() * 3, topK * 3);
        ChannelResult lexical = ChannelResult.failed("LEXICAL_UNAVAILABLE");
        ChannelResult vector = ChannelResult.failed("VECTOR_UNAVAILABLE");

        deadline.check();
        try {
            lexical = ChannelResult.ok(dependency("elasticsearch-lexical",
                () -> elasticsearchKnowledgeClient.searchLexical(organId, includePublic, query, candidateLimit)));
        } catch (KnowledgeDependencyException exception) {
            lexical = ChannelResult.failed("LEXICAL_UNAVAILABLE");
        }

        deadline.check();
        try {
            float[] embedding = dependency("embedding", () -> embeddingClient.embed(List.of(query)).getFirst());
            deadline.check();
            vector = ChannelResult.ok(dependency("elasticsearch-vector",
                () -> elasticsearchKnowledgeClient.searchVector(organId, includePublic, embedding, candidateLimit)));
        } catch (KnowledgeDependencyException exception) {
            vector = ChannelResult.failed(embeddingReason(exception));
        }

        if (!lexical.ok && !vector.ok) {
            throw new KnowledgeDependencyException("elasticsearch", KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }

        String retrievalMode;
        boolean degraded;
        String degradationReason;
        String baseScoreType;
        List<RetrievalCandidate> fused;
        if (lexical.ok && vector.ok) {
            retrievalMode = "HYBRID";
            degraded = false;
            degradationReason = null;
            baseScoreType = "RRF";
            fused = ReciprocalRankFusion.fuse(lexical.hits, vector.hits, candidateLimit);
        } else if (lexical.ok) {
            retrievalMode = "LEXICAL";
            degraded = true;
            degradationReason = vector.reason;
            baseScoreType = "LEXICAL";
            fused = lexical.hits;
        } else {
            retrievalMode = "VECTOR";
            degraded = true;
            degradationReason = lexical.reason;
            baseScoreType = "VECTOR";
            fused = vector.hits;
        }

        List<KnowledgeEvidenceVo> verified = verifyAll(deadline, organId, includePublic, fused);
        if (verified.isEmpty() && degraded) {
            throw new KnowledgeDependencyException("elasticsearch", KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }

        deadline.check();
        String scoreType = baseScoreType;
        List<KnowledgeEvidenceVo> sources;
        if (rerankProperties.isEnabled() && !verified.isEmpty()) {
            sources = rerank(query, verified, topK);
            scoreType = "RERANK";
        } else {
            sources = verified.stream().limit(topK).toList();
        }

        KnowledgeRetrieveVo result = new KnowledgeRetrieveVo();
        result.setAnswerable(!sources.isEmpty());
        result.setTraceId(PrincipalContextHolder.getTraceId());
        result.setReasonCode(sources.isEmpty() ? "NO_EVIDENCE" : null);
        result.setRetrievalMode(retrievalMode);
        result.setDegraded(degraded);
        result.setDegradationReason(degradationReason);
        result.setScoreType(scoreType);
        result.setSources(List.copyOf(sources));
        return result;
    }

    private KnowledgeRetrieveVo retrieveMilvus(Deadline deadline, Long organId, boolean includePublic,
                                               String query, int topK) {
        deadline.check();
        float[] vector = dependency("embedding", () -> embeddingClient.embed(List.of(query)).getFirst());
        deadline.check();
        List<MilvusSearchCandidate> candidates = dependency("milvus", () -> milvusKnowledgeClient.search(
            milvusProperties.getCollectionName(), organId, includePublic, List.of(), List.of(), vector,
            Math.min(retrieveProperties.getMaxTopK() * 3, topK * 3)));

        List<KnowledgeEvidenceVo> verified = new ArrayList<>();
        for (MilvusSearchCandidate candidate : candidates) {
            deadline.check();
            knowledgePublicEvidenceVerifier.verifyCandidate(organId, includePublic, candidate)
                .ifPresent(verified::add);
        }
        deadline.check();
        String scoreType = "VECTOR";
        List<KnowledgeEvidenceVo> sources;
        if (rerankProperties.isEnabled() && !verified.isEmpty()) {
            sources = rerank(query, verified, topK);
            scoreType = "RERANK";
        } else {
            sources = verified.stream().limit(topK).toList();
        }
        KnowledgeRetrieveVo result = new KnowledgeRetrieveVo();
        result.setAnswerable(!sources.isEmpty());
        result.setTraceId(PrincipalContextHolder.getTraceId());
        result.setReasonCode(sources.isEmpty() ? "NO_EVIDENCE" : null);
        result.setRetrievalMode("VECTOR");
        result.setDegraded(false);
        result.setScoreType(scoreType);
        result.setSources(List.copyOf(sources));
        return result;
    }

    private List<KnowledgeEvidenceVo> verifyAll(Deadline deadline, Long organId, boolean includePublic,
                                                List<RetrievalCandidate> candidates) {
        List<KnowledgeEvidenceVo> verified = new ArrayList<>();
        if (candidates == null) {
            return verified;
        }
        for (RetrievalCandidate candidate : candidates) {
            deadline.check();
            knowledgePublicEvidenceVerifier.verifyCandidate(organId, includePublic, candidate)
                .ifPresent(verified::add);
        }
        return verified;
    }

    private static String embeddingReason(KnowledgeDependencyException exception) {
        String code = exception.getErrorCode();
        if (KnowledgeErrorCode.EMBEDDING_NOT_CONFIGURED.code().equals(code)
            || KnowledgeErrorCode.EMBEDDING_OPERATION_FAILED.code().equals(code)
            || KnowledgeErrorCode.EMBEDDING_INVALID_RESPONSE.code().equals(code)) {
            return "EMBEDDING_UNAVAILABLE";
        }
        return "VECTOR_UNAVAILABLE";
    }

    private List<KnowledgeEvidenceVo> rerank(String query, List<KnowledgeEvidenceVo> evidence, int topK) {
        if (evidence.isEmpty()) {
            return List.of();
        }
        if (!rerankProperties.isEnabled()) {
            return evidence.stream().limit(topK).toList();
        }
        List<RerankScore> scores = dependency("rerank",
            () -> knowledgeRerankClient.rerank(query, evidence.stream().map(KnowledgeEvidenceVo::getContent).toList(), topK));
        return scores.stream().map(score -> {
            KnowledgeEvidenceVo item = evidence.get(score.index());
            item.setScore(score.score());
            return item;
        }).limit(topK).toList();
    }

    private int topK(Integer requested) {
        int value = requested == null ? retrieveProperties.getDefaultTopK() : requested;
        if (value < 1 || value > retrieveProperties.getMaxTopK()) {
            throw new BusinessException(KnowledgeErrorCode.INVALID_RETRIEVE_TOP_K);
        }
        return value;
    }

    private <T> T dependency(String name, DependencyCall<T> call) {
        try {
            return call.execute();
        } catch (KnowledgeDependencyException exception) {
            throw exception;
        } catch (BusinessException exception) {
            throw asDependency(name, exception);
        } catch (RuntimeException exception) {
            throw new KnowledgeDependencyException(name, KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE, exception);
        }
    }

    private KnowledgeDependencyException asDependency(String name, BusinessException exception) {
        if (exception instanceof KnowledgeDependencyException dependencyException) {
            return dependencyException;
        }
        ErrorCode code = isDependency(exception)
            ? resolveErrorCode(exception.getErrorCode())
            : KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE;
        return new KnowledgeDependencyException(name, code, exception);
    }

    private boolean isDependency(BusinessException exception) {
        return exception instanceof KnowledgeDependencyException
            || DEPENDENCY_CODES.contains(exception.getErrorCode());
    }

    private ErrorCode resolveErrorCode(String code) {
        for (KnowledgeErrorCode value : KnowledgeErrorCode.values()) {
            if (value.code().equals(code)) {
                return value;
            }
        }
        return KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE;
    }

    @FunctionalInterface
    private interface DependencyCall<T> {
        T execute();
    }

    private static final class ChannelResult {
        private final boolean ok;
        private final List<RetrievalCandidate> hits;
        private final String reason;

        private ChannelResult(boolean ok, List<RetrievalCandidate> hits, String reason) {
            this.ok = ok;
            this.hits = hits == null ? List.of() : hits;
            this.reason = reason;
        }

        static ChannelResult ok(List<RetrievalCandidate> hits) {
            return new ChannelResult(true, hits, null);
        }

        static ChannelResult failed(String reason) {
            return new ChannelResult(false, List.of(), reason);
        }
    }
}
