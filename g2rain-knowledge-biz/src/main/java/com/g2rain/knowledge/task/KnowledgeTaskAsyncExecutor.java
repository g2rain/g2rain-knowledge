package com.g2rain.knowledge.task;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.utils.Moments;
import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.knowledge.client.docling.DoclingClient;
import com.g2rain.knowledge.client.docling.DoclingProperties;
import com.g2rain.knowledge.client.storage.KnowledgeStorageClient;
import com.g2rain.knowledge.client.storage.SourceFileKind;
import com.g2rain.knowledge.client.storage.SourceMetadata;
import com.g2rain.knowledge.dao.KnowledgeRevisionDao;
import com.g2rain.knowledge.dao.KnowledgeTaskDao;
import com.g2rain.knowledge.dao.po.KnowledgeRevisionPo;
import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import com.g2rain.knowledge.domain.ChunkContent;
import com.g2rain.knowledge.domain.ChunkingProfile;
import com.g2rain.knowledge.domain.ChunkingResult;
import com.g2rain.knowledge.domain.KnowledgeChunkPolicy;
import com.g2rain.knowledge.service.KnowledgeIndexService;
import com.g2rain.knowledge.service.KnowledgeProcessPersistenceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Claims a committed PROCESS task on a virtual thread; processing stages follow in this executor. */
@Slf4j
@Component
public class KnowledgeTaskAsyncExecutor {
    private final String workerId = "knowledge-" + UUID.randomUUID();
    @Resource
    private KnowledgeTaskDao knowledgeTaskDao;
    @Resource private KnowledgeRevisionDao knowledgeRevisionDao;
    @Resource private KnowledgeStorageClient knowledgeStorageClient;
    @Resource private DoclingClient doclingClient;
    @Resource private DoclingProperties doclingProperties;
    @Resource private KnowledgeChunkPolicy knowledgeChunkPolicy;
    @Resource private KnowledgeProcessPersistenceService knowledgeProcessPersistenceService;
    @Resource private com.g2rain.knowledge.service.KnowledgeAnnotationService annotationService;
    @Resource private KnowledgeSyncTaskService syncTasks;
    @Resource private KnowledgeIndexService knowledgeIndexService;

    @Async("knowledgeTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void execute(KnowledgeTaskRequestedEvent event) {
        log.info("received KnowledgeTaskRequestedEvent: taskId={}, workerId={}", event.taskId(), workerId);
        KnowledgeTaskPo persisted = knowledgeTaskDao.selectByIdWithoutIsolation(event.taskId());
        if (persisted == null || persisted.getOrganId() == null) {
            log.warn("skip task event: task missing or organId null, taskId={}", event.taskId());
            return;
        }
        PrincipalContext organScope = PrincipalContext.of();
        organScope.setOrganId(persisted.getOrganId());
        PrincipalContextHolder.runWith(organScope, () -> executeInOrgan(persisted.getOrganId(), event.taskId()));
    }

    private void executeInOrgan(Long organId, Long taskId) {
        KnowledgeTaskPo task = knowledgeTaskDao.selectById(taskId);
        if (task == null || !Objects.equals(organId, task.getOrganId())
            || !Objects.equals(organId, PrincipalContextHolder.getOrganId())) {
            log.warn("skip task before claim: organ/task mismatch, taskId={}, organId={}, taskOrganId={}, principalOrganId={}, taskStatus={}",
                taskId, organId,
                task == null ? null : task.getOrganId(),
                PrincipalContextHolder.getOrganId(),
                task == null ? null : task.getTaskStatus());
            return;
        }
        LocalDateTime now = Moments.now();
        int claimed = knowledgeTaskDao.claim(organId, task.getId(), task.getVersion(), workerId,
            now.plus(Duration.ofMinutes(5)), now);
        if (claimed != 1) {
            log.warn("claim failed, task stays PENDING: taskId={}, organId={}, version={}, taskStatus={}, availableTime={}, now={}, workerId={}",
                task.getId(), organId, task.getVersion(), task.getTaskStatus(), task.getAvailableTime(), now, workerId);
            return;
        }
        KnowledgeTaskPo leased = knowledgeTaskDao.selectById(taskId);
        if (leased == null || !Objects.equals(workerId, leased.getLeaseOwner())) {
            log.warn("claim lost after update: taskId={}, organId={}, workerId={}", taskId, organId, workerId);
            return;
        }
        long leaseGeneration = leased.getLeaseGeneration() == null ? 0L : leased.getLeaseGeneration();
        int leasedVersion = leased.getVersion() == null ? task.getVersion() + 1 : leased.getVersion();
        processClaimed(organId, leased, workerId, leaseGeneration, leasedVersion);
    }

    @Async("knowledgeTaskExecutor")
    public void executeClaimed(TaskLease lease) {
        PrincipalContext scope = PrincipalContext.of();
        scope.setOrganId(lease.organId());
        PrincipalContextHolder.runWith(scope, () -> {
            KnowledgeTaskPo task = knowledgeTaskDao.selectById(lease.taskId());
            if (task != null && "RUNNING".equals(task.getTaskStatus())
                && Objects.equals(task.getLeaseOwner(), lease.workerId())
                && Objects.equals(task.getLeaseGeneration(), lease.generation())) {
                processClaimed(lease.organId(), task, lease.workerId(), lease.generation(), task.getVersion());
            }
        });
    }

    private void processClaimed(Long organId, KnowledgeTaskPo leased, String workerId,
                                long leaseGeneration, int leasedVersion) {
        log.info("claim succeeded: taskId={}, revisionId={}, organId={}, workerId={}, leaseGeneration={}",
            leased.getId(), leased.getRevisionId(), organId, workerId, leaseGeneration);
        if (!"PROCESS".equals(leased.getTaskType())) {
            log.warn("skip non-PROCESS task after claim: taskId={}, taskType={}", leased.getId(), leased.getTaskType());
            return;
        }
        KnowledgeRevisionPo revision = knowledgeRevisionDao.selectById(leased.getRevisionId());
        if (revision == null || !Objects.equals(organId, revision.getOrganId())) {
            log.warn("revision missing or organ mismatch after claim: taskId={}, revisionId={}, organId={}",
                leased.getId(), leased.getRevisionId(), organId);
            return;
        }
        try {
            log.info("PROCESS chunk start: taskId={}", leased.getId());
            ChunkingResult chunking = chunkRevision(revision);
            knowledgeChunkPolicy.validateManifest(chunking.chunks());
            log.info("PROCESS write parsed start: taskId={}, revisionId={}, chunkCount={}",
                leased.getId(), revision.getId(), chunking.chunks().size());
            String path = knowledgeStorageClient.writeParsedArtifacts(
                revision.getOrganId(), revision.getKnowledgeId(), revision.getId(), leased.getId(),
                chunking.documentMarkdown(), chunking.chunks());
            knowledgeProcessPersistenceService.saveParsed(revision, path, chunking.chunks(), chunking.parserName());
            log.info("PROCESS index start: taskId={}, revisionId={}", leased.getId(), revision.getId());
            knowledgeIndexService.index(revision.getId());
            if (annotationService != null) {
                try {
                    var batch = annotationService.annotateOrDefer(revision.getId());
                    if (batch != null && "PENDING".equals(batch.getBatchStatus())) {
                        syncTasks.enqueueAnnotation(organId, revision.getKnowledgeId(), revision.getId(), batch.getAnnotationGeneration());
                    }
                } catch (RuntimeException unavailable) {
                    syncTasks.enqueueAnnotation(organId, revision.getKnowledgeId(), revision.getId(),
                        Math.max(1L, revision.getAnnotationGeneration() == null ? 0L : revision.getAnnotationGeneration()));
                }
            }
            knowledgeProcessPersistenceService.complete(revision.getId());
            if (knowledgeTaskDao.complete(organId, leased.getId(), workerId,
                leaseGeneration, leasedVersion, Moments.now()) != 1) {
                log.warn("PROCESS completion rejected by lease fence: taskId={}, revisionId={}, leaseGeneration={}",
                    leased.getId(), revision.getId(), leaseGeneration);
                return;
            }
            log.info("PROCESS completed: taskId={}, revisionId={}, workerId={}", leased.getId(), revision.getId(), workerId);
        } catch (Exception exception) {
            log.error("PROCESS failed: taskId={}, traceId={}, code=PROCESS_PARSE_FAILED", leased.getId(), leased.getTraceId());
            knowledgeProcessPersistenceService.fail(leased.getRevisionId());
            knowledgeTaskDao.fail(organId, leased.getId(), workerId, leaseGeneration, leasedVersion,
                "PROCESS_PARSE_FAILED",
                "知识加工失败",
                Moments.now());
        }
    }

    private ChunkingResult chunkRevision(KnowledgeRevisionPo revision) throws Exception {
        ChunkingProfile profile = ChunkingProfile.defaults(doclingProperties.getChunkingMaxTokens());
        if ("FAQ".equals(revision.getSourceType())) {
            List<ChunkContent> chunks = knowledgeChunkPolicy.chunkFaq(
                revision.getFaqQuestion(), revision.getFaqAnswer(), profile);
            String markdown = "# " + Objects.requireNonNullElse(revision.getFaqQuestion(), "")
                + "\n\n" + Objects.requireNonNullElse(revision.getFaqAnswer(), "");
            return new ChunkingResult(markdown, chunks, KnowledgeChunkPolicy.PARSER_FAQ);
        }
        SourceFileKind kind = SourceFileKind.fromStored(revision.getSourceFileName(), revision.getSourceContentType());
        if (kind == null) {
            throw new IllegalStateException("unsupported source file kind");
        }
        if (revision.getSourceStoragePath() == null || revision.getSourceStoragePath().isBlank()) {
            throw new IllegalStateException("source storage path missing for revisionId=" + revision.getId());
        }
        try (InputStream source = knowledgeStorageClient.openSource(revision.getSourceStoragePath())) {
            log.info("PROCESS docling chunk start: revisionId={}", revision.getId());
            return doclingClient.chunkFile(
                source,
                new SourceMetadata(revision.getSourceFileName(), revision.getSourceContentType(), revision.getSourceFileSize()),
                kind.doclingFromFormat(),
                profile);
        }
    }

}
