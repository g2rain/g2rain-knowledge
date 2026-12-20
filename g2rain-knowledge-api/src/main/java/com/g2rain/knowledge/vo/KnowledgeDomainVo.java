package com.g2rain.knowledge.vo;

import com.g2rain.common.json.AdminCompanyCondition;
import com.g2rain.common.json.ConditionalJsonIgnore;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "业务领域 VO")
public class KnowledgeDomainVo extends BaseVo {

    @Schema(description = "机构标识")
    private Long organId;

    @Schema(description = "领域编码")
    private String domainCode;

    @Schema(description = "领域名称")
    private String domainName;

    @Schema(description = "说明")
    private String description;

    @Schema(description = "是否默认领域")
    private Boolean isDefault;

    @Schema(description = "绑定本体编码；空表示简单模式")
    private String ontologyCode;

    @Schema(description = "本体来源机构")
    private Long ontologyOrganId;

    @Schema(description = "术语语言")
    private String lang;

    @Schema(description = "绑定代次")
    private Long bindingGeneration;

    @Schema(description = "状态 ACTIVE/INACTIVE")
    private String status;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "检索模式：SIMPLE / ONTOLOGY")
    private String retrievalMode;

    @Schema(description = "删除标识")
    @ConditionalJsonIgnore(adminCompany = AdminCompanyCondition.TRUE)
    private Boolean deleteFlag;
}
