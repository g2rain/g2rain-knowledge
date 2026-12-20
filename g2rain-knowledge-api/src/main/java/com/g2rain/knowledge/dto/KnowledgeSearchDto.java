package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Independent full-text search; no embedding / rerank / generation. */
@Getter
@Setter
@Schema(description = "知识全文搜索请求")
public class KnowledgeSearchDto extends BaseDto {

    @NotBlank
    @Size(max = 2000)
    @Schema(description = "检索文本", requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 2000)
    private String query;

    @Schema(description = "是否包含跨机构公共知识；缺省/null/false 为否")
    private Boolean includePublic;

    @Schema(description = "每页主题数，默认 10，上限 50")
    private Integer pageSize;

    @Schema(description = "不透明游标；省略表示首页")
    private String cursor;
}
