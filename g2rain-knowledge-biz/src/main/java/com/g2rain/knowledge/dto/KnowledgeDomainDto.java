package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseDto;
import com.g2rain.common.validation.CreateGroup;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "业务领域保存 DTO")
public class KnowledgeDomainDto extends BaseDto {

    @Schema(description = "机构标识（服务端填充）")
    private Long organId;

    @NotBlank(groups = CreateGroup.class)
    @Size(max = 64)
    @Schema(description = "领域编码（新增必填）", maxLength = 64)
    private String domainCode;

    @NotBlank(groups = CreateGroup.class)
    @Size(max = 128)
    @Schema(description = "领域名称（新增必填）", maxLength = 128)
    private String domainName;

    @Size(max = 512)
    @Schema(description = "说明", maxLength = 512)
    private String description;

    @Size(max = 32)
    @Schema(description = "状态 ACTIVE/INACTIVE；省略默认 ACTIVE", maxLength = 32)
    private String status;

    @Schema(description = "排序；省略默认 0")
    private Integer sortOrder;

    @Size(max = 16)
    @Schema(description = "术语语言；省略默认 zh-CN", maxLength = 16)
    private String lang;
}
