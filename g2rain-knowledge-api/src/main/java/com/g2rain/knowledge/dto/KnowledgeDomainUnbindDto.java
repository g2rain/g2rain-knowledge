package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "领域解绑本体，恢复简单模式")
public class KnowledgeDomainUnbindDto extends BaseDto {

    @NotNull
    @Schema(description = "领域标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long domainId;

    @NotNull
    @Schema(description = "乐观锁版本", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer expectedVersion;
}
