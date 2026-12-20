package com.g2rain.knowledge.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "全文搜索命中片段")
@JsonIgnoreProperties({"id", "createTime", "updateTime"})
public class KnowledgeSearchHitVo extends BaseVo {
    private Long chunkId;
    private Long revisionId;
    private String section;
    private Integer page;
    private String snippet;
    private Float score;
}
