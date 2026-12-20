package com.g2rain.knowledge.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "领域绑定结果")
@JsonIgnoreProperties({"id", "createTime", "updateTime"})
public class KnowledgeDomainBindResultVo extends BaseVo {
    private Long domainId;
    private Long bindingGeneration;
    private String ontologyCode;
    private Long ontologyOrganId;
    private String lang;
    @Schema(description = "绑定时刻本体是否可达；不可达仍保留绑定，增强降级")
    private boolean ontologyAvailable;
    private String availabilityMessage;
}
