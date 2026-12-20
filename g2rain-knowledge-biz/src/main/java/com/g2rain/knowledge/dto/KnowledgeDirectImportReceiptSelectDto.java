package com.g2rain.knowledge.dto;

import com.g2rain.common.model.BaseSelectListDto;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class KnowledgeDirectImportReceiptSelectDto extends BaseSelectListDto {
    private String idempotencyKey;
}
