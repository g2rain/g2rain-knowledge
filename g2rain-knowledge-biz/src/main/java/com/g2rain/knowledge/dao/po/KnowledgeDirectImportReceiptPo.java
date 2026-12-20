package com.g2rain.knowledge.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 直接导入幂等回执。
 * 关联表名: knowledge_direct_import_receipt
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class KnowledgeDirectImportReceiptPo extends BasePo {

    private Long organId;
    private String idempotencyKey;
    /** CLAIMED | COMPLETED | FAILED */
    private String receiptStatus;
    private String resultJson;
    private Boolean deleteFlag;
}
