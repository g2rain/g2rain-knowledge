-- RQ-009 从已完成 RQ-008 的库升级，仅执行一次。MySQL 8.0.13+，8.0.16 之前由服务校验 CHECK 规则。
-- 先备份并确认当前库，暂停写入，遇错停止。DDL 隐式提交，不支持整份脚本事务回滚。
-- 未发布的早期 RQ-009 草案表若已存在，先核查并单独迁移，不用 IF NOT EXISTS 掩盖结构冲突。
-- 回退期保留 knowledge_tag 及 tags_json；旧服务可继续插入 domain_id 为空的主题。
-- 新服务接管、停止旧版写入且结束回退窗口后，执行配套 finalize 脚本。

-- 仅从当前 PROCESS 实现升级。下列查询有结果时停止，先人工核对旧版任务，不猜测阶段结果。
SELECT task_type, COUNT(*) FROM knowledge_task WHERE task_type <> 'PROCESS' OR revision_id IS NULL GROUP BY task_type;
CREATE TEMPORARY TABLE rq009_task_guard (guard_id INT PRIMARY KEY);
INSERT INTO rq009_task_guard VALUES (0);
INSERT INTO rq009_task_guard SELECT 0 FROM knowledge_task WHERE task_type <> 'PROCESS' OR revision_id IS NULL LIMIT 1;
DROP TEMPORARY TABLE rq009_task_guard;

CREATE TABLE `knowledge_domain` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `domain_code` VARCHAR(64) NOT NULL COMMENT '机构内稳定领域编码',
    `domain_name` VARCHAR(128) NOT NULL COMMENT '领域名称',
    `description` VARCHAR(1024) NULL COMMENT '领域描述',
    `is_default` TINYINT NOT NULL DEFAULT 0 COMMENT '系统默认领域[0:否,1:是]',
    `ontology_code` VARCHAR(64) NULL COMMENT '空值为简单模式；绑定时跟随已发布活动版本',
    `ontology_organ_id` BIGINT NULL COMMENT '已确认的本体来源机构；未知时禁用跨请求编码匹配',
    `lang` VARCHAR(16) NOT NULL DEFAULT 'zh-CN' COMMENT '本体术语语言',
    `binding_generation` BIGINT NOT NULL DEFAULT 1 COMMENT '本领域绑定代次，重新绑定同一本体也递增',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '领域状态[ACTIVE:有效, INACTIVE:停用]',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `create_user_id` BIGINT NULL COMMENT '创建用户标识',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_domain_code_del` (`organ_id`, `domain_code`, (IF(delete_flag = 0, 0, NULL))),
    UNIQUE KEY `uk_organ_default_domain` (`organ_id`, (IF(delete_flag = 0 AND is_default = 1, 0, NULL))),
    INDEX `idx_organ_ontology_del` (`organ_id`, `ontology_code`, (IF(delete_flag = 0, 0, NULL))),
    CHECK (is_default IN (0,1) AND (is_default = 0 OR (status = 'ACTIVE' AND delete_flag = 0))),
    CHECK (binding_generation > 0 AND (ontology_code IS NOT NULL OR ontology_organ_id IS NULL)),
    CHECK (ontology_code IS NULL OR CHAR_LENGTH(TRIM(ontology_code)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识业务领域及可选本体绑定，非权限边界';

CREATE TABLE `knowledge_annotation_batch` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `knowledge_id` BIGINT NOT NULL COMMENT '知识主题标识',
    `revision_id` BIGINT NOT NULL COMMENT '知识修订标识',
    `domain_id` BIGINT NOT NULL COMMENT '标注时主题所属领域',
    `binding_generation` BIGINT NOT NULL COMMENT '标注时领域绑定代次',
    `lang` VARCHAR(16) NOT NULL COMMENT '标注时的术语语言',
    `ontology_code` VARCHAR(64) NOT NULL COMMENT '标注所用本体编码',
    `ontology_organ_id` BIGINT NULL COMMENT '本体来源机构',
    `ontology_version_no` INT NULL COMMENT '故障待补偿时可未知；READY和EMPTY必须指定已发布版本',
    `annotation_generation` BIGINT NOT NULL COMMENT '标注代次；换版/回滚均递增',
    `batch_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '状态[PENDING:待补偿, READY:可用, EMPTY:无可靠命中, FAILED:失败]',
    `term_snapshot_checksum` VARCHAR(64) NULL COMMENT '术语快照校验和；缺失时增强降级',
    `extract_strategy_version` VARCHAR(32) NULL COMMENT '抽词与接纳策略版本',
    `item_count` INT NOT NULL DEFAULT 0 COMMENT '明细条数',
    `error_summary` VARCHAR(1024) NULL COMMENT '失败摘要；禁止写入原文',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    CHECK (batch_status IN ('PENDING','FAILED') OR (batch_status IN ('READY','EMPTY') AND ontology_version_no IS NOT NULL)),
    UNIQUE KEY `uk_organ_revision_generation_del` (`organ_id`, `revision_id`, `annotation_generation`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_status_del` (`organ_id`, `batch_status`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_knowledge_revision_del` (`organ_id`, `knowledge_id`, `revision_id`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='本体标注批次；权威在MySQL，ES仅投影摘要字段';

CREATE TABLE `knowledge_annotation_item` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `batch_id` BIGINT NOT NULL COMMENT '标注批次标识',
    `revision_id` BIGINT NOT NULL COMMENT '知识修订标识',
    `chunk_id` BIGINT NOT NULL COMMENT '切片标识，与knowledge_chunk.id一致',
    `content_sha256` CHAR(64) NOT NULL COMMENT '切片正文哈希；补标前核对',
    `element_kind` VARCHAR(32) NOT NULL COMMENT '元素类型[CONCEPT,ACTION,ENTITY]',
    `element_code` VARCHAR(128) NOT NULL COMMENT '本体元素编码',
    `related_concept_code` VARCHAR(128) NULL COMMENT '动作作用概念等推导关联；不可冒充正文提及',
    `match_strategy` VARCHAR(32) NOT NULL COMMENT '匹配策略[CODE,LABEL]；TOKEN不入正向标注',
    `field_source` VARCHAR(32) NOT NULL COMMENT '来源字段[TITLE,TITLE_PATH,BODY,FAQ_QUESTION,FAQ_ANSWER]',
    `offset_start` INT NULL COMMENT '原始字段内UTF-16码元偏移，从0开始，含起点',
    `offset_end` INT NULL COMMENT '原始字段内UTF-16码元偏移，不含终点；无直接位置时两端均空',
    `relation_source` VARCHAR(32) NULL COMMENT '关联来源[EXPLICIT:原文确认,INFERRED:本体推导]，仅确认组合可投影为组合键',
    `annotation_fingerprint` CHAR(64) NOT NULL COMMENT 'SHA-256，按切片、哈希、元素类型与编码、字段与原文区间、关联概念及来源规范编码',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    CHECK ((offset_start IS NULL AND offset_end IS NULL) OR (offset_start IS NOT NULL AND offset_end IS NOT NULL AND offset_start >= 0 AND offset_end > offset_start)),
    UNIQUE KEY `uk_organ_batch_fingerprint_del` (`organ_id`, `batch_id`, `annotation_fingerprint`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_chunk_del` (`organ_id`, `chunk_id`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_revision_kind_code_del` (`organ_id`, `revision_id`, `element_kind`, `element_code`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='本体标注明细；不存正文，仅存定位与编码';

ALTER TABLE `knowledge_category`
    ADD COLUMN `is_default` TINYINT NOT NULL DEFAULT 0 COMMENT '系统默认分类[0:否,1:是]' AFTER `category_name`,
    ADD UNIQUE KEY `uk_organ_default_category` (`organ_id`, (IF(delete_flag = 0 AND is_default = 1, 0, NULL))),
    ADD CHECK (is_default IN (0,1) AND (is_default = 0 OR (status = 'ACTIVE' AND delete_flag = 0)));

ALTER TABLE `knowledge_item`
    MODIFY COLUMN `priority` INT NOT NULL DEFAULT 0 COMMENT '运营与同主题并列排序优先级，数值越大越靠前',
    ADD COLUMN `domain_id` BIGINT NULL COMMENT '所属业务领域，服务校验同机构，未指定时填默认领域' AFTER `category_id`,
    ADD COLUMN `projection_version` BIGINT NOT NULL DEFAULT 0 COMMENT '主题投影版本，业务变更与同步任务入队在同一事务原子递增' AFTER `domain_id`,
    ADD INDEX `idx_organ_domain_del` (`organ_id`, `domain_id`, (IF(delete_flag = 0, 0, NULL)));

ALTER TABLE `knowledge_revision`
    MODIFY COLUMN `embedding_profile` VARCHAR(64) NULL COMMENT '向量配置键，如 qwen-4096-v1；与索引及维度对应，审核通过后写入',
    ADD COLUMN `annotation_generation` BIGINT NOT NULL DEFAULT 0 COMMENT '修订目标标注代次，换域、换版、回滚及重新补标时递增' AFTER `embedding_model`,
    ADD COLUMN `active_annotation_batch_id` BIGINT NULL COMMENT '通过完整性校验的生效批次；代次失效时清空' AFTER `annotation_generation`;

-- 回退窗口内允许旧 PROCESS 写入缺省主题。旧消费者退出后才允许投递 SYNC，回退前暂停同步消费者并隔离未完成 SYNC。
-- 先补齐 init 已有、存量缺的租约/快照列，再加 RQ-009 同步与阶段列及 CHECK（CHECK 引用 cancel_requested）。
ALTER TABLE `knowledge_task`
    ADD COLUMN `input_snapshot` JSON NULL COMMENT '不可变处理输入快照，不含正文或凭据' AFTER `idempotency_key`,
    ADD COLUMN `lease_generation` BIGINT NOT NULL DEFAULT 0 COMMENT '任务租约 fencing 代次' AFTER `lease_expire_time`,
    ADD COLUMN `cancel_requested` TINYINT NOT NULL DEFAULT 0 COMMENT '运行中任务协作取消标识' AFTER `lease_generation`,
    ADD INDEX `idx_task_dispatch_lease_del` (`task_status`, `available_time`, `lease_expire_time`, (IF(delete_flag = 0, 0, NULL)));

ALTER TABLE `knowledge_task`
    ADD COLUMN `knowledge_id` BIGINT NULL COMMENT '知识主题标识' AFTER `organ_id`,
    MODIFY COLUMN `revision_id` BIGINT NULL COMMENT '加工与补标必填，主题投影可空',
    MODIFY COLUMN `task_type` VARCHAR(32) NOT NULL COMMENT '任务类型[PROCESS:版本加工,SYNC:增量同步]',
    ADD COLUMN `sync_type` VARCHAR(32) NULL COMMENT '同步类型[PROJECTION:投影同步,ANNOTATION:本体补标]' AFTER `task_type`,
    ADD COLUMN `projection_version` BIGINT NULL COMMENT '投影同步目标版本，取自主题' AFTER `sync_type`,
    ADD COLUMN `annotation_generation` BIGINT NULL COMMENT '补标目标代次，取自修订' AFTER `projection_version`,
    ADD COLUMN `parse_status` VARCHAR(32) NULL COMMENT '解析及切片阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]' AFTER `annotation_generation`,
    ADD COLUMN `embedding_status` VARCHAR(32) NULL COMMENT '向量化阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]' AFTER `parse_status`,
    ADD COLUMN `annotation_status` VARCHAR(32) NULL COMMENT '本体标注阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]' AFTER `embedding_status`,
    ADD COLUMN `index_status` VARCHAR(32) NULL COMMENT '暂存索引阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]' AFTER `annotation_status`,
    ADD UNIQUE KEY `uk_task_projection_del` (`organ_id`, `knowledge_id`, `projection_version`, (IF(delete_flag = 0, 0, NULL))),
    ADD UNIQUE KEY `uk_task_annotation_del` (`organ_id`, `revision_id`, `annotation_generation`, (IF(delete_flag = 0, 0, NULL))),
    ADD INDEX `idx_task_dispatch_type` (`task_type`, `sync_type`, `task_status`, `available_time`, (IF(delete_flag = 0, 0, NULL))),
    ADD CHECK (
        (task_type = 'PROCESS' AND revision_id IS NOT NULL AND sync_type IS NULL
            AND projection_version IS NULL AND annotation_generation IS NULL)
        OR (task_type = 'SYNC' AND sync_type IS NOT NULL
            AND parse_status IS NULL AND embedding_status IS NULL AND annotation_status IS NULL AND index_status IS NULL
            AND ((sync_type = 'PROJECTION' AND projection_version IS NOT NULL AND projection_version > 0
                    AND annotation_generation IS NULL AND cancel_requested = 0)
                OR (sync_type = 'ANNOTATION' AND revision_id IS NOT NULL AND annotation_generation IS NOT NULL
                    AND annotation_generation > 0 AND projection_version IS NULL)))
    ),
    ADD CHECK (parse_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    ADD CHECK (embedding_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    ADD CHECK (annotation_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    ADD CHECK (index_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    COMMENT='统一知识加工与增量同步任务表';

-- 仅迁移时分配种子 ID。新领域表每机构一条，以机构 ID 为初始主键。
-- 分类在停写窗口内使用已有最大 ID 之后的连续空位。运行期仍由服务分配 ID。
-- 系统分类通过 is_default 标识；保留用户已有 DEFAULT 编码及同名分类。
-- 无历史主题和分类的机构由服务首次使用时初始化。已有主题的分类与更新时间保持不变。
START TRANSACTION;

INSERT INTO `knowledge_domain` (id, organ_id, domain_code, domain_name, is_default)
SELECT o.organ_id, o.organ_id, 'DEFAULT', '默认领域', 1
FROM (SELECT organ_id FROM knowledge_item UNION SELECT organ_id FROM knowledge_category) o;

INSERT INTO `knowledge_category` (id, organ_id, category_code, category_name, is_default)
SELECT seed.max_id + ROW_NUMBER() OVER (ORDER BY d.organ_id), d.organ_id,
       CASE WHEN c.id IS NULL THEN 'DEFAULT' ELSE CONCAT('SYS_', REPLACE(UUID(), '-', '')) END,
       '默认分类', 1
FROM knowledge_domain d
CROSS JOIN (SELECT COALESCE(MAX(id), 0) AS max_id FROM knowledge_category) seed
LEFT JOIN knowledge_category c ON c.organ_id = d.organ_id AND c.category_code = 'DEFAULT' AND c.delete_flag = 0
WHERE d.is_default = 1 AND d.delete_flag = 0;

UPDATE knowledge_item i
JOIN knowledge_domain d ON d.organ_id = i.organ_id AND d.is_default = 1 AND d.delete_flag = 0
SET i.domain_id = d.id, i.update_time = i.update_time
WHERE i.domain_id IS NULL;

UPDATE knowledge_task t
JOIN knowledge_revision r ON r.organ_id = t.organ_id AND r.id = t.revision_id
SET t.knowledge_id = r.knowledge_id, t.update_time = t.update_time
WHERE t.knowledge_id IS NULL;

COMMIT;
