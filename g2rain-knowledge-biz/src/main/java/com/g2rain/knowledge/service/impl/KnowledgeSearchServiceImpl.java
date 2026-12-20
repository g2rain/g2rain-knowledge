package com.g2rain.knowledge.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.knowledge.client.KnowledgeDependencyException;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchKnowledgeClient;
import com.g2rain.knowledge.client.elasticsearch.ElasticsearchProperties;
import com.g2rain.knowledge.client.retrieve.RetrievalCandidate;
import com.g2rain.knowledge.dto.KnowledgeSearchDto;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.knowledge.service.KnowledgeAccessService;
import com.g2rain.knowledge.service.KnowledgePublicEvidenceVerifier;
import com.g2rain.knowledge.service.KnowledgeSearchService;
import com.g2rain.knowledge.vo.KnowledgeEvidenceVo;
import com.g2rain.knowledge.vo.KnowledgeSearchHitVo;
import com.g2rain.knowledge.vo.KnowledgeSearchItemVo;
import com.g2rain.knowledge.vo.KnowledgeSearchVo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Independent full-text search over ES. No embedding / rerank / generation.
 * Cursor encodes ES search_after plus already-returned knowledge ids.
 */
@Service
public class KnowledgeSearchServiceImpl implements KnowledgeSearchService {
    private static final JsonCodec JSON = JsonCodecFactory.instance();
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_HITS_PER_TOPIC = 2;
    private static final int SLICE_BATCH = 40;
    private static final int MAX_SCAN_ROUNDS = 25;

    @Resource private KnowledgeAccessService knowledgeAccessService;
    @Resource private KnowledgePublicEvidenceVerifier knowledgePublicEvidenceVerifier;
    @Resource private ElasticsearchKnowledgeClient elasticsearchKnowledgeClient;
    @Resource private ElasticsearchProperties elasticsearchProperties;

    @Override
    public KnowledgeSearchVo search(KnowledgeSearchDto dto) {
        if (!elasticsearchProperties.isEnabled()) {
            throw new KnowledgeDependencyException("elasticsearch", KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        Long organId = knowledgeAccessService.requireOrganId();
        boolean includePublic = Boolean.TRUE.equals(dto.getIncludePublic());
        String query = dto.getQuery().trim();
        int pageSize = pageSize(dto.getPageSize());
        SearchCursor cursor = decodeCursor(dto.getCursor());

        Map<Long, KnowledgeSearchItemVo> pageTopics = new LinkedHashMap<>();
        Set<Long> seen = new LinkedHashSet<>(cursor.seenKnowledgeIds());
        List<Object> searchAfter = cursor.searchAfter() == null ? List.of() : new ArrayList<>(cursor.searchAfter());
        boolean exhausted = false;
        List<Object> lastConsumedSort = searchAfter;

        try {
            for (int round = 0; round < MAX_SCAN_ROUNDS && pageTopics.size() < pageSize; round++) {
                ElasticsearchKnowledgeClient.LexicalPage lexicalPage = elasticsearchKnowledgeClient.searchLexicalPage(
                    organId, includePublic, query, SLICE_BATCH,
                    searchAfter.isEmpty() ? null : searchAfter);
                List<RetrievalCandidate> hits = lexicalPage.hits();
                if (hits.isEmpty()) {
                    exhausted = true;
                    break;
                }
                for (int i = 0; i < hits.size(); i++) {
                    RetrievalCandidate candidate = hits.get(i);
                    var evidenceOpt = knowledgePublicEvidenceVerifier.verifyCandidate(organId, includePublic, candidate);
                    if (evidenceOpt.isEmpty()) {
                        continue;
                    }
                    KnowledgeEvidenceVo evidence = evidenceOpt.get();
                    if (seen.contains(evidence.getKnowledgeId()) && !pageTopics.containsKey(evidence.getKnowledgeId())) {
                        continue;
                    }
                    KnowledgeSearchItemVo item = pageTopics.computeIfAbsent(evidence.getKnowledgeId(), id -> toItem(evidence));
                    if (item.getHits().size() < MAX_HITS_PER_TOPIC) {
                        item.getHits().add(toHit(evidence));
                    }
                }
                // Replay this slice on the next request if it contains unreturned topics.
                // The cursor's seen IDs suppress precisely the topics already delivered.
                if (pageTopics.size() > pageSize) {
                    lastConsumedSort = searchAfter;
                    break;
                }
                searchAfter = lexicalPage.nextSearchAfter() == null ? List.of() : lexicalPage.nextSearchAfter();
                lastConsumedSort = searchAfter;
                if (!lexicalPage.hasMore()) {
                    exhausted = true;
                    break;
                }
                if (pageTopics.size() >= pageSize) {
                    break;
                }
            }
        } catch (BusinessException exception) {
            throw new KnowledgeDependencyException("elasticsearch", KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE, exception);
        } catch (RuntimeException exception) {
            throw new KnowledgeDependencyException("elasticsearch", KnowledgeErrorCode.DEPENDENCY_UNAVAILABLE, exception);
        }

        List<KnowledgeSearchItemVo> page = List.copyOf(pageTopics.values()).stream().limit(pageSize).toList();
        boolean hasMore = !exhausted;

        Set<Long> nextSeen = new LinkedHashSet<>(seen);
        for (KnowledgeSearchItemVo item : page) {
            nextSeen.add(item.getKnowledgeId());
        }

        KnowledgeSearchVo result = new KnowledgeSearchVo();
        result.setItems(page);
        result.setHasMore(hasMore);
        result.setNextCursor(hasMore ? encodeCursor(new SearchCursor(
            lastConsumedSort == null ? List.of() : lastConsumedSort,
            List.copyOf(nextSeen))) : null);
        return result;
    }

    private static KnowledgeSearchItemVo toItem(KnowledgeEvidenceVo evidence) {
        KnowledgeSearchItemVo item = new KnowledgeSearchItemVo();
        item.setKnowledgeId(evidence.getKnowledgeId());
        item.setOrganId(evidence.getOrganId());
        item.setTitle(evidence.getTitle());
        item.setRevisionNo(evidence.getRevisionNo());
        item.setVisibility(evidence.getVisibility());
        item.setHits(new ArrayList<>());
        return item;
    }

    private static KnowledgeSearchHitVo toHit(KnowledgeEvidenceVo evidence) {
        KnowledgeSearchHitVo hit = new KnowledgeSearchHitVo();
        hit.setChunkId(evidence.getChunkId());
        hit.setRevisionId(evidence.getRevisionId());
        hit.setSection(evidence.getSection());
        hit.setPage(evidence.getPage());
        hit.setSnippet(snippet(evidence.getContent()));
        hit.setScore(evidence.getScore());
        return hit;
    }

    private static String snippet(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        return trimmed.length() <= 240 ? trimmed : trimmed.substring(0, 240) + "…";
    }

    private static int pageSize(Integer requested) {
        int value = requested == null ? DEFAULT_PAGE_SIZE : requested;
        if (value < 1 || value > MAX_PAGE_SIZE) {
            throw new BusinessException(KnowledgeErrorCode.INVALID_RETRIEVE_TOP_K);
        }
        return value;
    }

    private static SearchCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return new SearchCursor(List.of(), List.of());
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            // legacy offset-only cursor → start over rather than truncate
            if (raw.chars().allMatch(Character::isDigit)) {
                return new SearchCursor(List.of(), List.of());
            }
            SearchCursor decoded = JSON.str2obj(raw, SearchCursor.class);
            if (decoded == null) {
                return new SearchCursor(List.of(), List.of());
            }
            return new SearchCursor(
                decoded.searchAfter() == null ? List.of() : decoded.searchAfter(),
                decoded.seenKnowledgeIds() == null ? List.of() : decoded.seenKnowledgeIds());
        } catch (RuntimeException exception) {
            throw new BusinessException(KnowledgeErrorCode.INVALID_RETRIEVE_TOP_K);
        }
    }

    private static String encodeCursor(SearchCursor cursor) {
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(JSON.obj2str(cursor).getBytes(StandardCharsets.UTF_8));
    }

    public static final class SearchCursor {
        private List<Object> searchAfter = List.of();
        private List<Long> seenKnowledgeIds = List.of();

        public SearchCursor() {
        }

        public SearchCursor(List<Object> searchAfter, List<Long> seenKnowledgeIds) {
            this.searchAfter = searchAfter == null ? List.of() : searchAfter;
            this.seenKnowledgeIds = seenKnowledgeIds == null ? List.of() : seenKnowledgeIds;
        }

        public List<Object> getSearchAfter() { return searchAfter; }
        public List<Long> getSeenKnowledgeIds() { return seenKnowledgeIds; }

        public List<Object> searchAfter() {
            return searchAfter;
        }

        public void setSearchAfter(List<Object> searchAfter) {
            this.searchAfter = searchAfter;
        }

        public List<Long> seenKnowledgeIds() {
            return seenKnowledgeIds;
        }

        public void setSeenKnowledgeIds(List<Long> seenKnowledgeIds) {
            this.seenKnowledgeIds = seenKnowledgeIds;
        }
    }
}
