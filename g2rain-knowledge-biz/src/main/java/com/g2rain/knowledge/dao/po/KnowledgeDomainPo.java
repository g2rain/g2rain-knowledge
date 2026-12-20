package com.g2rain.knowledge.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 知识业务领域及可选本体绑定（RQ-009）。
 * 关联表名: knowledge_domain
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class KnowledgeDomainPo extends BasePo {

    private Long organId;
    private String domainCode;
    private String domainName;
    private String description;
    private Boolean isDefault;
    private String ontologyCode;
    private Long ontologyOrganId;
    private String lang;
    private Long bindingGeneration;
    private String status;
    private Integer sortOrder;
    private Long createUserId;
    private Boolean deleteFlag;
}
