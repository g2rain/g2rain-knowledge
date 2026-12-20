-- RQ-009: durable direct-import idempotency receipt
CREATE TABLE IF NOT EXISTS `knowledge_direct_import_receipt` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `idempotency_key` VARCHAR(128) NOT NULL COMMENT '客户端幂等键',
    `receipt_status` VARCHAR(32) NOT NULL COMMENT '回执状态[CLAIMED,COMPLETED,FAILED]',
    `result_json` JSON NULL COMMENT '导入结果快照',
    `create_time` TIMESTAMP(3) NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` TIMESTAMP(3) NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_idempotency_del` (`organ_id`, `idempotency_key`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='直接导入幂等回执；唯一键领取请求';
