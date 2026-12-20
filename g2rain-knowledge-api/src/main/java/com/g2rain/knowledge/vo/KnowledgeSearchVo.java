package com.g2rain.knowledge.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Schema(description = "知识全文搜索结果")
@JsonIgnoreProperties({"id", "createTime", "updateTime"})
public class KnowledgeSearchVo extends BaseVo {
    private List<KnowledgeSearchItemVo> items;
    private boolean hasMore;
    private String nextCursor;
}
