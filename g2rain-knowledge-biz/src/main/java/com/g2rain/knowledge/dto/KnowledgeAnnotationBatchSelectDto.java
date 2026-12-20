package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseSelectListDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "标注批次查询")
public class KnowledgeAnnotationBatchSelectDto extends BaseSelectListDto {
    private Long organId;
    private Long knowledgeId;
    private Long revisionId;
    private Long annotationGeneration;
    private String batchStatus;
}
