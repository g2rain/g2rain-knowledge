package com.g2rain.knowledge.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 本体标注批次（RQ-009）。
 * 关联表名: knowledge_annotation_batch
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class KnowledgeAnnotationBatchPo extends BasePo {

    private Long organId;
    private Long knowledgeId;
    private Long revisionId;
    private Long domainId;
    private Long bindingGeneration;
    private String lang;
    private String ontologyCode;
    private Long ontologyOrganId;
    private Integer ontologyVersionNo;
    private Long annotationGeneration;
    private String batchStatus;
    private String termSnapshotChecksum;
    private String extractStrategyVersion;
    private Integer itemCount;
    private String errorSummary;
    private Boolean deleteFlag;
}
