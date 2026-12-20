package com.g2rain.knowledge.service.impl;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.exception.BusinessException;
import com.g2rain.knowledge.enums.KnowledgeErrorCode;
import com.g2rain.common.utils.Moments;
import com.g2rain.knowledge.client.ontology.OntologySemanticClient;
import com.g2rain.knowledge.client.ontology.ResolvedMention;
import com.g2rain.knowledge.client.storage.KnowledgeStorageClient;
import com.g2rain.knowledge.dao.KnowledgeAnnotationBatchDao;
import com.g2rain.knowledge.dao.KnowledgeAnnotationItemDao;
import com.g2rain.knowledge.dao.KnowledgeChunkDao;
import com.g2rain.knowledge.dao.KnowledgeDomainDao;
import com.g2rain.knowledge.dao.KnowledgeItemDao;
import com.g2rain.knowledge.dao.KnowledgeRevisionDao;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationBatchPo;
import com.g2rain.knowledge.dao.po.KnowledgeAnnotationItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeChunkPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;
import com.g2rain.knowledge.dao.po.KnowledgeItemPo;
import com.g2rain.knowledge.dao.po.KnowledgeRevisionPo;
import com.g2rain.knowledge.domain.ContentHashes;
import com.g2rain.knowledge.dto.KnowledgeAnnotationBatchSelectDto;
import com.g2rain.knowledge.dto.KnowledgeChunkSelectDto;
import com.g2rain.knowledge.ontology.OntologyTermProvider;
import com.g2rain.knowledge.ontology.OntologyTermSnapshot;
import com.g2rain.knowledge.ontology.OntologyTermSnapshotKey;
import com.g2rain.knowledge.service.KnowledgeAnnotationService;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class KnowledgeAnnotationServiceImpl implements KnowledgeAnnotationService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeAnnotationServiceImpl.class);
    private static final String STRATEGY_V1 = "controlled-v1";
    private static final int MAX_MENTIONS = 64;

    @Resource private KnowledgeRevisionDao knowledgeRevisionDao;
    @Resource private KnowledgeItemDao knowledgeItemDao;
    @Resource private KnowledgeDomainDao knowledgeDomainDao;
    @Resource private KnowledgeChunkDao knowledgeChunkDao;
    @Resource private KnowledgeAnnotationBatchDao knowledgeAnnotationBatchDao;
    @Resource private KnowledgeAnnotationItemDao knowledgeAnnotationItemDao;
    @Resource private KnowledgeStorageClient knowledgeStorageClient;
    @Resource private OntologyTermProvider ontologyTermProvider;
    @Resource private OntologySemanticClient ontologySemanticClient;

    private IdGenerator idGenerator;

    @Qualifier("idGenerator")
    @Autowired(required = false)
    public void setIdGenerator(IdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Override
    public boolean isOntologyMode(Long domainId) {
        if (domainId == null) {
            return false;
        }
        KnowledgeDomainPo domain = knowledgeDomainDao.selectById(domainId);
        return domain != null && domain.getOntologyCode() != null && !domain.getOntologyCode().isBlank();
    }

    @Override
    @Transactional
    public KnowledgeAnnotationBatchPo annotateOrDefer(Long revisionId) {
        KnowledgeRevisionPo revision = knowledgeRevisionDao.selectById(revisionId);
        if (revision == null) {
            return null;
        }
        KnowledgeItemPo item = knowledgeItemDao.selectById(revision.getKnowledgeId());
        if (item == null || item.getDomainId() == null) {
            return null;
        }
        KnowledgeDomainPo domain = knowledgeDomainDao.selectById(item.getDomainId());
        if (domain == null || domain.getOntologyCode() == null || domain.getOntologyCode().isBlank()) {
            return null;
        }

        long generation = Math.max(1L, revision.getAnnotationGeneration() == null ? 0L : revision.getAnnotationGeneration());
        KnowledgeAnnotationBatchSelectDto query = new KnowledgeAnnotationBatchSelectDto();
        query.setOrganId(revision.getOrganId());
        query.setRevisionId(revisionId);
        query.setAnnotationGeneration(generation);
        List<KnowledgeAnnotationBatchPo> existing = knowledgeAnnotationBatchDao.selectList(query);
        if (!existing.isEmpty() && !"PENDING".equals(existing.getFirst().getBatchStatus())) {
            return existing.getFirst();
        }

        OntologyTermSnapshotKey key = new OntologyTermSnapshotKey(
            revision.getOrganId(),
            domain.getId(),
            domain.getBindingGeneration(),
            domain.getOntologyOrganId(),
            domain.getOntologyCode(),
            null,
            domain.getLang() == null ? "zh-CN" : domain.getLang()
        );

        Optional<OntologyTermSnapshot> snapshot = safeSnapshot(key);
        KnowledgeAnnotationBatchPo batch = new KnowledgeAnnotationBatchPo();
        batch.setId(existing.isEmpty() ? idGenerator.generateId() : existing.getFirst().getId());
        if (!existing.isEmpty()) {
            batch.setVersion(existing.getFirst().getVersion());
        }
        batch.setOrganId(revision.getOrganId());
        batch.setKnowledgeId(revision.getKnowledgeId());
        batch.setRevisionId(revisionId);
        batch.setDomainId(domain.getId());
        batch.setBindingGeneration(domain.getBindingGeneration() == null ? 1L : domain.getBindingGeneration());
        batch.setLang(key.lang());
        batch.setOntologyCode(domain.getOntologyCode());
        batch.setOntologyOrganId(domain.getOntologyOrganId());
        batch.setAnnotationGeneration(generation);
        batch.setExtractStrategyVersion(STRATEGY_V1);
        batch.setItemCount(0);
        batch.setCreateTime(Moments.now());
        batch.setUpdateTime(batch.getCreateTime());

        if (snapshot.isEmpty() || snapshot.get().isEmpty() || snapshot.get().key().ontologyVersionNo() == null
            || snapshot.get().key().ontologyVersionNo() <= 0) {
            batch.setBatchStatus("PENDING");
            batch.setErrorSummary("TERM_SNAPSHOT_UNAVAILABLE");
            saveBatch(batch, existing.isEmpty());
            log.info("annotation deferred pending term snapshot: revisionId={}, domainId={}", revisionId, domain.getId());
            return batch;
        }

        batch.setTermSnapshotChecksum(snapshot.get().checksum());

        KnowledgeChunkSelectDto chunkQuery = new KnowledgeChunkSelectDto();
        chunkQuery.setRevisionId(revisionId);
        List<KnowledgeChunkPo> chunks = knowledgeChunkDao.selectList(chunkQuery);
        List<FieldText> fields = new ArrayList<>();
        if (item.getKnowledgeName() != null && !item.getKnowledgeName().isBlank()) {
            fields.add(new FieldText(null, null, "TITLE", item.getKnowledgeName()));
        }
        for (KnowledgeChunkPo chunk : chunks) {
            if (chunk.getTitlePath() != null && !chunk.getTitlePath().isBlank()) {
                fields.add(new FieldText(chunk.getId(), chunk.getContentSha256(), "TITLE_PATH", chunk.getTitlePath()));
            }
            String body = readChunkBody(revision, chunk);
            if (body != null && !body.isBlank()) {
                String sha = chunk.getContentSha256() == null || chunk.getContentSha256().isBlank()
                    ? ContentHashes.sha256Utf8(body)
                    : chunk.getContentSha256();
                fields.add(new FieldText(chunk.getId(), sha, "BODY", body));
            }
        }

        Set<String> mentionSet = new LinkedHashSet<>();
        for (FieldText field : fields) {
            for (String mention : ontologyTermProvider.extractMentions(snapshot.get(), field.text())) {
                mentionSet.add(mention);
                if (mentionSet.size() >= MAX_MENTIONS) {
                    break;
                }
            }
            if (mentionSet.size() >= MAX_MENTIONS) {
                break;
            }
        }
        List<String> mentions = List.copyOf(mentionSet);
        if (mentions.isEmpty()) {
            batch.setBatchStatus("EMPTY");
            batch.setOntologyVersionNo(snapshot.get().key().ontologyVersionNo());
            batch.setErrorSummary("NO_CONTROLLED_HIT");
            saveBatch(batch, existing.isEmpty());
            return batch;
        }

        List<ResolvedMention> resolved = new ArrayList<>();
        for (int start = 0; start < mentions.size(); start += 5) {
            resolved.addAll(ontologySemanticClient.resolveVersion(domain.getOntologyOrganId(),
                domain.getOntologyCode(), key.lang(), snapshot.get().key().ontologyVersionNo(),
                mentions.subList(start, Math.min(start + 5, mentions.size()))));
        }
        if (resolved.isEmpty()) {
            batch.setBatchStatus("PENDING");
            batch.setErrorSummary("RESOLVE_UNAVAILABLE_OR_EMPTY");
            saveBatch(batch, existing.isEmpty());
            return batch;
        }

        Map<String, ResolvedMention> byMention = new LinkedHashMap<>();
        for (ResolvedMention hit : resolved) {
            if (hit == null || hit.deprecated() || hit.elementCode() == null || hit.elementCode().isBlank()) {
                continue;
            }
            String keyMention = hit.mention() == null ? "" : hit.mention().toLowerCase(Locale.ROOT);
            byMention.putIfAbsent(keyMention, hit);
            if (hit.preferredName() != null) {
                byMention.putIfAbsent(hit.preferredName().toLowerCase(Locale.ROOT), hit);
            }
        }
        if (byMention.isEmpty()) {
            batch.setBatchStatus("EMPTY");
            batch.setOntologyVersionNo(snapshot.get().key().ontologyVersionNo());
            batch.setErrorSummary("NO_RESOLVED_CODE");
            saveBatch(batch, existing.isEmpty());
            return batch;
        }

        LocalDateTime now = Moments.now();
        List<KnowledgeAnnotationItemPo> items = new ArrayList<>();
        Set<String> fingerprints = new LinkedHashSet<>();
        for (FieldText field : fields) {
            if (field.chunkId() == null) {
                // TITLE 无切片：挂到第一个切片，或跳过无 chunk 的定位
                continue;
            }
            String lower = field.text().toLowerCase(Locale.ROOT);
            for (Map.Entry<String, ResolvedMention> entry : byMention.entrySet()) {
                String needle = entry.getKey();
                if (needle.isBlank()) {
                    continue;
                }
                int start = lower.indexOf(needle);
                if (start < 0) {
                    continue;
                }
                int end = start + needle.length();
                ResolvedMention hit = entry.getValue();
                String fingerprint = ContentHashes.sha256Utf8(String.join("|",
                    String.valueOf(field.chunkId()),
                    nullToEmpty(field.contentSha256()),
                    nullToEmpty(hit.elementKind()),
                    nullToEmpty(hit.elementCode()),
                    field.fieldSource(),
                    String.valueOf(start),
                    String.valueOf(end),
                    "",
                    "EXPLICIT"));
                if (!fingerprints.add(fingerprint)) {
                    continue;
                }
                KnowledgeAnnotationItemPo row = new KnowledgeAnnotationItemPo();
                row.setId(idGenerator.generateId());
                row.setOrganId(revision.getOrganId());
                row.setBatchId(batch.getId());
                row.setRevisionId(revisionId);
                row.setChunkId(field.chunkId());
                row.setContentSha256(field.contentSha256());
                row.setElementKind(hit.elementKind() == null ? "CONCEPT" : hit.elementKind());
                row.setElementCode(hit.elementCode());
                row.setMatchStrategy(hit.matchStrategy() == null ? "LABEL" : hit.matchStrategy());
                row.setFieldSource(field.fieldSource());
                row.setOffsetStart(start);
                row.setOffsetEnd(end);
                row.setRelationSource("EXPLICIT");
                row.setAnnotationFingerprint(fingerprint);
                row.setCreateTime(now);
                row.setUpdateTime(now);
                items.add(row);
            }
        }

        // 标题命中且无切片时，仍记到修订级：复用首切片定位，offset 置空表示无直接位置
        if (items.isEmpty() && !chunks.isEmpty()) {
            KnowledgeChunkPo first = chunks.getFirst();
            String title = item.getKnowledgeName() == null ? "" : item.getKnowledgeName();
            String lowerTitle = title.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, ResolvedMention> entry : byMention.entrySet()) {
                if (entry.getKey().isBlank() || !lowerTitle.contains(entry.getKey())) {
                    continue;
                }
                ResolvedMention hit = entry.getValue();
                String sha = first.getContentSha256() == null ? ContentHashes.sha256Utf8("") : first.getContentSha256();
                String fingerprint = ContentHashes.sha256Utf8(String.join("|",
                    String.valueOf(first.getId()), sha,
                    nullToEmpty(hit.elementKind()), nullToEmpty(hit.elementCode()),
                    "TITLE", "", "", "", "EXPLICIT"));
                if (!fingerprints.add(fingerprint)) {
                    continue;
                }
                KnowledgeAnnotationItemPo row = new KnowledgeAnnotationItemPo();
                row.setId(idGenerator.generateId());
                row.setOrganId(revision.getOrganId());
                row.setBatchId(batch.getId());
                row.setRevisionId(revisionId);
                row.setChunkId(first.getId());
                row.setContentSha256(sha);
                row.setElementKind(hit.elementKind() == null ? "CONCEPT" : hit.elementKind());
                row.setElementCode(hit.elementCode());
                row.setMatchStrategy(hit.matchStrategy() == null ? "LABEL" : hit.matchStrategy());
                row.setFieldSource("TITLE");
                row.setRelationSource("EXPLICIT");
                row.setAnnotationFingerprint(fingerprint);
                row.setCreateTime(now);
                row.setUpdateTime(now);
                items.add(row);
            }
        }

        batch.setOntologyVersionNo(snapshot.get().key().ontologyVersionNo());
        if (items.isEmpty()) {
            batch.setBatchStatus("EMPTY");
            batch.setItemCount(0);
            batch.setErrorSummary("NO_LOCATED_HIT");
            saveBatch(batch, existing.isEmpty());
            return batch;
        }

        batch.setBatchStatus("READY");
        batch.setItemCount(items.size());
        batch.setErrorSummary(null);
        saveBatch(batch, existing.isEmpty());
        knowledgeAnnotationItemDao.insertBatch(items);
        log.info("annotation completed: revisionId={}, batchId={}, itemCount={}", revisionId, batch.getId(), items.size());
        return batch;
    }

    private void saveBatch(KnowledgeAnnotationBatchPo batch, boolean create) {
        if (create) {
            knowledgeAnnotationBatchDao.insert(batch);
        } else if (knowledgeAnnotationBatchDao.updateByVersion(batch) != 1) {
            throw new BusinessException(KnowledgeErrorCode.ANNOTATION_VERSION_CONFLICT);
        }
    }

    private String readChunkBody(KnowledgeRevisionPo revision, KnowledgeChunkPo chunk) {
        if (revision.getParsedStoragePath() == null || chunk.getSourceLocator() == null) {
            return null;
        }
        try {
            return knowledgeStorageClient.readParsedChunk(revision.getParsedStoragePath(), chunk.getSourceLocator());
        } catch (RuntimeException exception) {
            log.warn("read chunk body failed: revisionId={}, chunkId={}",
                revision.getId(), chunk.getId());
            return null;
        }
    }

    private Optional<OntologyTermSnapshot> safeSnapshot(OntologyTermSnapshotKey key) {
        try {
            return ontologyTermProvider.snapshot(key);
        } catch (RuntimeException exception) {
            log.warn("term provider snapshot failed: domainId={}, code=TERM_SNAPSHOT_UNAVAILABLE", key.domainId());
            return Optional.empty();
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record FieldText(Long chunkId, String contentSha256, String fieldSource, String text) {
    }
}
