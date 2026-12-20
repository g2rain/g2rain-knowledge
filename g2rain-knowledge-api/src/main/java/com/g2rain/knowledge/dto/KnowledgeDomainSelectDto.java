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
@Schema(description = "业务领域查询入参 DTO")
public class KnowledgeDomainSelectDto extends BaseSelectListDto {

    @Schema(description = "机构标识")
    private Long organId;

    @Schema(description = "领域编码")
    private String domainCode;

    @Schema(description = "领域名称")
    private String domainName;

    @Schema(description = "是否默认领域")
    private Boolean isDefault;

    @Schema(description = "本体编码")
    private String ontologyCode;

    @Schema(description = "状态")
    private String status;
}
