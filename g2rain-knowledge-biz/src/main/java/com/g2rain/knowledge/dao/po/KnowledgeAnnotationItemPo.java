package com.g2rain.knowledge.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 本体标注明细（RQ-009）。
 * 关联表名: knowledge_annotation_item
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class KnowledgeAnnotationItemPo extends BasePo {

    private Long organId;
    private Long batchId;
    private Long revisionId;
    private Long chunkId;
    private String contentSha256;
    private String elementKind;
    private String elementCode;
    private String relatedConceptCode;
    private String matchStrategy;
    private String fieldSource;
    private Integer offsetStart;
    private Integer offsetEnd;
    private String relationSource;
    private String annotationFingerprint;
    private Boolean deleteFlag;
}
