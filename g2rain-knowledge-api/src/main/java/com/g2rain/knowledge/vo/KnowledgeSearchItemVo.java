package com.g2rain.knowledge.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Schema(description = "全文搜索主题结果")
@JsonIgnoreProperties({"id", "createTime", "updateTime"})
public class KnowledgeSearchItemVo extends BaseVo {
    private Long knowledgeId;
    private Long organId;
    private String title;
    private String revisionNo;
    private String visibility;
    private List<KnowledgeSearchHitVo> hits;
}
