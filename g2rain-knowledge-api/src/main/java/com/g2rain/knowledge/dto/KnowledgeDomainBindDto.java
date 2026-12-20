package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "领域绑定已发布本体")
public class KnowledgeDomainBindDto extends BaseDto {

    @NotNull
    @Schema(description = "领域标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long domainId;

    @NotBlank
    @Size(max = 64)
    @Schema(description = "本体编码", requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64)
    private String ontologyCode;

    @Schema(description = "本体来源机构；省略时使用当前机构")
    private Long ontologyOrganId;

    @Size(max = 16)
    @Schema(description = "术语语言，默认 zh-CN", maxLength = 16)
    private String lang;

    @NotNull
    @Schema(description = "乐观锁版本", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer expectedVersion;
}
