package com.g2rain.knowledge.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 统一知识加工与增量同步任务表 PO（RQ-009）。
 * 关联表名: knowledge_task
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class KnowledgeTaskPo extends BasePo {

    private Long organId;
    private Long knowledgeId;
    private Long revisionId;
    /** PROCESS | SYNC */
    private String taskType;
    /** PROJECTION | ANNOTATION；仅 SYNC */
    private String syncType;
    private Long projectionVersion;
    private Long annotationGeneration;
    private String parseStatus;
    private String embeddingStatus;
    private String annotationStatus;
    private String indexStatus;
    private String taskStatus;
    private String idempotencyKey;
    private String inputSnapshot;
    private Integer attemptNo;
    private LocalDateTime availableTime;
    private String leaseOwner;
    private LocalDateTime leaseExpireTime;
    private Long leaseGeneration;
    private Boolean cancelRequested;
    private String providerName;
    private String modelName;
    private String traceId;
    private LocalDateTime startedTime;
    private LocalDateTime finishedTime;
    private String errorCode;
    private String errorSummary;
    private Boolean deleteFlag;
}
