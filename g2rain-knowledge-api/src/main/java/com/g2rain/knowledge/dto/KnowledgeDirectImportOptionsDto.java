package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 直接导入选项：每个文件新建主题与首版草稿；不要求预建主题。
 */
@Getter
@Setter
@Schema(description = "知识直接导入选项")
public class KnowledgeDirectImportOptionsDto extends BaseDto {

    @NotBlank
    @Size(max = 128)
    @Schema(description = "幂等键；同一次请求重试须传相同值", requiredMode = Schema.RequiredMode.REQUIRED)
    private String idempotencyKey;

    @Schema(description = "可选分类；省略时使用默认分类")
    private Long categoryId;

    @Schema(description = "可选领域；省略时使用默认领域")
    private Long domainId;

    @Schema(description = "导入成功后是否提交审核，默认 false")
    private Boolean submitReview;
}
