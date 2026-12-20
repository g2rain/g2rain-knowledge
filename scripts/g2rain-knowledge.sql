-- =============================================
-- g2rain_knowledge 数据库表结构
-- MySQL 8.0.13+；8.0.16 之前 CHECK 不强制执行，服务层始终校验同样的业务不变量。
-- RQ-009 目标结构，需配套新版本服务。存量库使用 migrations 目录的升级脚本。
-- 仅用于首次初始化；脚本会删除并重建知识库表，禁止在已有业务数据的环境重复执行
-- 约定：ID 由服务生成；organ_id 为机构/租户隔离键；不使用物理外键。
-- 含逻辑删除条件的索引统一使用函数键 (IF(delete_flag = 0, 0, NULL))，仅有效记录参与索引语义。
-- =============================================

-- 创建数据库
CREATE DATABASE IF NOT EXISTS `g2rain_knowledge` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `g2rain_knowledge`;

-- =============================================
-- 清理（依赖表优先）
-- =============================================
DROP TABLE IF EXISTS `knowledge_feedback`;
DROP TABLE IF EXISTS `knowledge_direct_import_receipt`;
DROP TABLE IF EXISTS `knowledge_annotation_item`;
DROP TABLE IF EXISTS `knowledge_annotation_batch`;
DROP TABLE IF EXISTS `knowledge_answer_template`;
DROP TABLE IF EXISTS `knowledge_release`;
DROP TABLE IF EXISTS `knowledge_task`;
DROP TABLE IF EXISTS `knowledge_chunk`;
DROP TABLE IF EXISTS `knowledge_revision`;
DROP TABLE IF EXISTS `knowledge_item`;
DROP TABLE IF EXISTS `knowledge_domain`;
DROP TABLE IF EXISTS `knowledge_category`;

-- =============================================
-- 1. 知识分类表 (knowledge_category)
-- 组织级扁平运营分类；不使用父子树。分类不承担权限、隔离或检索过滤。
-- =============================================
CREATE TABLE `knowledge_category` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `category_code` VARCHAR(64) NOT NULL COMMENT '分类编码',
    `category_name` VARCHAR(128) NOT NULL COMMENT '分类名称',
    `is_default` TINYINT NOT NULL DEFAULT 0 COMMENT '系统默认分类[0:否,1:是]',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态[ACTIVE:有效, INACTIVE:停用]',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `remark` VARCHAR(512) NULL COMMENT '备注',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_category_code_del` (`organ_id`, `category_code`, (IF(delete_flag = 0, 0, NULL))),
    UNIQUE KEY `uk_organ_default_category` (`organ_id`, (IF(delete_flag = 0 AND is_default = 1, 0, NULL))),
    CHECK (is_default IN (0,1) AND (is_default = 0 OR (status = 'ACTIVE' AND delete_flag = 0))),
    INDEX `idx_organ_status_del_sort` (`organ_id`, `status`, (IF(delete_flag = 0, 0, NULL)), `sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识分类表';

-- =============================================
-- 2. 业务领域表 (knowledge_domain) · RQ-009
-- 每机构可建多个领域。初始化或首次导入时由服务幂等创建默认领域和默认分类。
-- is_default 标识系统记录，不按名称认领用户数据。禁止停用、删除或取消默认记录。
-- 绑定、解绑、来源或语言变化时原子递增 binding_generation；切换领域时废弃旧标注。
-- =============================================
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

-- =============================================
-- 3. 知识主题表 (knowledge_item)
-- =============================================
CREATE TABLE `knowledge_item` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `category_id` BIGINT NULL COMMENT '知识分类标识',
    `domain_id` BIGINT NOT NULL COMMENT '所属业务领域，服务校验同机构，未指定时填默认领域',
    `projection_version` BIGINT NOT NULL DEFAULT 0 COMMENT '主题投影版本，业务变更与同步任务入队在同一事务原子递增',
    `knowledge_key` VARCHAR(128) NOT NULL COMMENT '稳定业务键，如 refund_policy',
    `knowledge_name` VARCHAR(256) NOT NULL COMMENT '知识名称',
    `knowledge_type` VARCHAR(32) NOT NULL COMMENT '知识类型[DOCUMENT:文档, FAQ:问答]',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态[ACTIVE:有效, INACTIVE:停用]',
    `description` VARCHAR(1024) NULL COMMENT '知识说明',
    `priority` INT NOT NULL DEFAULT 0 COMMENT '运营与同主题并列排序优先级，数值越大越靠前',
    `visibility` VARCHAR(16) NOT NULL DEFAULT 'PRIVATE' COMMENT '共享范围[PRIVATE:仅本机构, PUBLIC:公共知识]',
    `create_user_id` BIGINT NULL COMMENT '创建用户标识',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_knowledge_key_del` (`organ_id`, `knowledge_key`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_domain_del` (`organ_id`, `domain_id`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_category_type_status_del` (`organ_id`, `category_id`, `knowledge_type`, `status`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_visibility_del` (`visibility`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识主题表';

-- =============================================
-- 4. 知识版本表 (knowledge_revision)
-- =============================================
CREATE TABLE `knowledge_revision` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `knowledge_id` BIGINT NOT NULL COMMENT '知识主题标识',
    `revision_no` VARCHAR(64) NOT NULL COMMENT '版本号，如 v3 或 2026.10.03',
    `source_type` VARCHAR(32) NOT NULL COMMENT '来源类型[FILE:文件, FAQ:结构化问答]',
    `revision_status` VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT '版本状态[DRAFT,PARSING,PARSE_FAILED,REVIEWING,INDEXING,INDEX_FAILED,READY_TO_PUBLISH,PUBLISHED,DEPRECATED,REJECTED]',
    `source_file_name` VARCHAR(512) NULL COMMENT '净化后的原始文件名',
    `source_content_type` VARCHAR(128) NULL COMMENT '原始文件MIME类型',
    `source_storage_path` VARCHAR(1024) NULL COMMENT '受控本地存储相对路径',
    `source_sha256` CHAR(64) NULL COMMENT '原始文件SHA-256',
    `source_file_size` BIGINT NULL COMMENT '原始文件大小，单位字节',
    `faq_question` TEXT NULL COMMENT 'FAQ标准问题，仅FAQ来源使用',
    `faq_answer` MEDIUMTEXT NULL COMMENT 'FAQ标准答案，仅FAQ来源使用',
    `parser_name` VARCHAR(64) NULL COMMENT '解析器名称，如 Docling',
    `parser_version` VARCHAR(64) NULL COMMENT '解析器版本',
    `parser_task_id` VARCHAR(128) NULL COMMENT '解析服务任务标识',
    `parsed_storage_path` VARCHAR(1024) NULL COMMENT '结构化解析产物相对路径',
    `chunk_count` INT NOT NULL DEFAULT 0 COMMENT '切片数量',
    `index_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '索引状态[PENDING,INDEXING,INDEXED,FAILED,DELETING,DELETED]',
    `embedding_profile` VARCHAR(64) NULL COMMENT '向量配置键，如 qwen-4096-v1；与索引及维度对应，审核通过后写入',
    `embedding_model` VARCHAR(128) NULL COMMENT '外部向量模型标识',
    `annotation_generation` BIGINT NOT NULL DEFAULT 0 COMMENT '修订目标标注代次，换域、换版、回滚及重新补标时递增',
    `active_annotation_batch_id` BIGINT NULL COMMENT '通过完整性校验的生效批次；代次失效时清空',
    `index_completed_time` TIMESTAMP NULL COMMENT '索引完成时间',
    `reviewer_user_id` BIGINT NULL COMMENT '审核用户标识',
    `review_time` TIMESTAMP NULL COMMENT '审核时间',
    `review_comment` VARCHAR(1024) NULL COMMENT '审核意见',
    `create_user_id` BIGINT NULL COMMENT '创建用户标识',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_knowledge_revision_del` (`organ_id`, `knowledge_id`, `revision_no`, (IF(delete_flag = 0, 0, NULL))),
    UNIQUE KEY `uk_organ_knowledge_single_draft_del` (`organ_id`, `knowledge_id`, (IF(delete_flag = 0 AND revision_status = 'DRAFT', 0, NULL))),
    INDEX `idx_organ_knowledge_status_index_del` (`organ_id`, `knowledge_id`, `revision_status`, `index_status`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_source_hash_del` (`organ_id`, `source_sha256`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识版本表';

-- =============================================
-- 5. 知识切片清单表 (knowledge_chunk)
-- =============================================
CREATE TABLE `knowledge_chunk` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `revision_id` BIGINT NOT NULL COMMENT '知识版本标识',
    `chunk_no` INT NOT NULL COMMENT '版本内切片序号，从1开始',
    `parent_chunk_no` INT NULL COMMENT '父级切片序号',
    `source_locator` VARCHAR(1024) NOT NULL COMMENT '解析产物内的受控定位符',
    `title_path` JSON NULL COMMENT '标题层级路径，不保存完整正文',
    `page_start` INT NULL COMMENT '起始页码',
    `page_end` INT NULL COMMENT '结束页码',
    `token_count` INT NULL COMMENT '切片token数量',
    `content_sha256` CHAR(64) NOT NULL COMMENT '切片正文SHA-256',
    `chunk_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '切片状态[PENDING,INDEXED,FAILED,DELETED]',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_revision_chunk_del` (`organ_id`, `revision_id`, `chunk_no`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_revision_status_del` (`organ_id`, `revision_id`, `chunk_status`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识切片清单表';

-- =============================================
-- 6. 知识处理任务表 (knowledge_task)
-- PROCESS 每次加工一行，解析含切片。阶段为空表示旧任务未记录或不适用；新加工显式初始化为 PENDING。
-- SYNC 独立入队，PROJECTION 在业务事务内随主题投影版本递增写入；ANNOTATION 按修订目标代次补标。
-- 统一租约、重试与幂等。投影任务不可人工取消，领取前按类型路由，过期执行者不得覆盖新版本。
-- =============================================
CREATE TABLE `knowledge_task` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `knowledge_id` BIGINT NOT NULL COMMENT '知识主题标识',
    `revision_id` BIGINT NULL COMMENT '加工与补标必填，主题投影可空',
    `task_type` VARCHAR(32) NOT NULL COMMENT '任务类型[PROCESS:版本加工,SYNC:增量同步]',
    `sync_type` VARCHAR(32) NULL COMMENT '同步类型[PROJECTION:投影同步,ANNOTATION:本体补标]',
    `projection_version` BIGINT NULL COMMENT '投影同步目标版本，取自主题',
    `annotation_generation` BIGINT NULL COMMENT '补标目标代次，取自修订',
    `parse_status` VARCHAR(32) NULL COMMENT '解析及切片阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]',
    `embedding_status` VARCHAR(32) NULL COMMENT '向量化阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]',
    `annotation_status` VARCHAR(32) NULL COMMENT '本体标注阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]',
    `index_status` VARCHAR(32) NULL COMMENT '暂存索引阶段[PENDING,RUNNING,SUCCESS,FAILED,SKIPPED]',
    `task_status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态[PENDING,RUNNING,SUCCESS,FAILED,CANCELED]',
    `idempotency_key` VARCHAR(128) NOT NULL COMMENT '幂等键',
    `input_snapshot` JSON NULL COMMENT '不可变处理输入快照，不含正文或凭据',
    `attempt_no` INT NOT NULL DEFAULT 0 COMMENT '尝试次数',
    `available_time` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务可被领取时间，用于处理任务延迟重试',
    `lease_owner` VARCHAR(128) NULL COMMENT '当前任务工作者标识',
    `lease_expire_time` TIMESTAMP NULL COMMENT '任务领取租约到期时间',
    `lease_generation` BIGINT NOT NULL DEFAULT 0 COMMENT '任务租约 fencing 代次',
    `cancel_requested` TINYINT NOT NULL DEFAULT 0 COMMENT '运行中任务协作取消标识',
    `provider_name` VARCHAR(64) NULL COMMENT '外部提供方名称',
    `model_name` VARCHAR(128) NULL COMMENT '模型标识',
    `trace_id` VARCHAR(64) NULL COMMENT '调用链标识',
    `started_time` TIMESTAMP NULL COMMENT '开始时间',
    `finished_time` TIMESTAMP NULL COMMENT '完成时间',
    `error_code` VARCHAR(64) NULL COMMENT '安全错误码',
    `error_summary` VARCHAR(1024) NULL COMMENT '净化后的错误摘要，不得含原文或Secret',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_task_idempotency_del` (`organ_id`, `idempotency_key`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_revision_type_status_del` (`organ_id`, `revision_id`, `task_type`, `task_status`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_status_available_del` (`organ_id`, `task_status`, `available_time`, (IF(delete_flag = 0, 0, NULL))),
    UNIQUE KEY `uk_task_projection_del` (`organ_id`, `knowledge_id`, `projection_version`, (IF(delete_flag = 0, 0, NULL))),
    UNIQUE KEY `uk_task_annotation_del` (`organ_id`, `revision_id`, `annotation_generation`, (IF(delete_flag = 0, 0, NULL))),
    CHECK (
        (task_type = 'PROCESS' AND revision_id IS NOT NULL AND sync_type IS NULL
            AND projection_version IS NULL AND annotation_generation IS NULL)
        OR (task_type = 'SYNC' AND sync_type IS NOT NULL
            AND parse_status IS NULL AND embedding_status IS NULL AND annotation_status IS NULL AND index_status IS NULL
            AND ((sync_type = 'PROJECTION' AND projection_version IS NOT NULL AND projection_version > 0
                    AND annotation_generation IS NULL AND cancel_requested = 0)
                OR (sync_type = 'ANNOTATION' AND revision_id IS NOT NULL AND annotation_generation IS NOT NULL
                    AND annotation_generation > 0 AND projection_version IS NULL)))
    ),
    CHECK (parse_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    CHECK (embedding_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    CHECK (annotation_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    CHECK (index_status IN ('PENDING','RUNNING','SUCCESS','FAILED','SKIPPED')),
    INDEX `idx_task_dispatch_lease_del` (`task_status`, `available_time`, `lease_expire_time`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_task_dispatch_type` (`task_type`, `sync_type`, `task_status`, `available_time`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一知识加工与增量同步任务表';

-- =============================================
-- 7. 知识发布选择表 (knowledge_release)
-- =============================================
CREATE TABLE `knowledge_release` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `knowledge_id` BIGINT NOT NULL COMMENT '知识主题标识',
    `active_revision_id` BIGINT NULL COMMENT '当前生产生效版本标识',
    `release_status` VARCHAR(32) NOT NULL DEFAULT 'UNPUBLISHED' COMMENT '发布状态[UNPUBLISHED,PUBLISHED,SUSPENDED]',
    `published_user_id` BIGINT NULL COMMENT '最近发布用户标识',
    `published_time` TIMESTAMP NULL COMMENT '最近发布时间',
    `release_reason` VARCHAR(512) NULL COMMENT '发布或变更原因',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_knowledge_release_del` (`organ_id`, `knowledge_id`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_active_revision_status_del` (`organ_id`, `active_revision_id`, `release_status`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识发布选择表';

-- =============================================
-- 8. 知识回复模板表 (knowledge_answer_template)
-- 按机构维护问答回复模板，模型仍由服务端配置。
-- =============================================
CREATE TABLE `knowledge_answer_template` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `template_code` VARCHAR(64) NOT NULL COMMENT '稳定模板编码，机构内唯一',
    `template_name` VARCHAR(128) NOT NULL COMMENT '模板展示名称',
    `system_prompt` MEDIUMTEXT NOT NULL COMMENT '服务端回复模板内容',
    `status` VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态[ACTIVE,INACTIVE]',
    `remark` VARCHAR(512) NULL COMMENT '管理备注',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_organ_answer_template_code_del` (`organ_id`, `template_code`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_answer_template_status_del` (`organ_id`, `status`, (IF(delete_flag = 0, 0, NULL)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识回复模板表';

-- =============================================
-- 9. 知识反馈表 (knowledge_feedback)
-- =============================================
CREATE TABLE `knowledge_feedback` (
    `id` BIGINT NOT NULL COMMENT '主键标识',
    `organ_id` BIGINT NOT NULL COMMENT '机构标识',
    `revision_id` BIGINT NULL COMMENT '关联知识版本标识',
    `chunk_id` BIGINT NULL COMMENT '关联知识切片标识',
    `trace_id` VARCHAR(64) NULL COMMENT 'Agent调用链标识',
    `feedback_type` VARCHAR(32) NOT NULL COMMENT '反馈类型[LOW_SCORE,WRONG_ANSWER,MANUAL_TAKEOVER,CORRECTED]',
    `feedback_status` VARCHAR(32) NOT NULL DEFAULT 'OPEN' COMMENT '处理状态[OPEN,PROCESSING,RESOLVED,IGNORED]',
    `feedback_summary` VARCHAR(1024) NULL COMMENT '净化后的反馈摘要',
    `corrected_answer` MEDIUMTEXT NULL COMMENT '人工修正答案，受知识运营权限保护',
    `operator_user_id` BIGINT NULL COMMENT '提交或处理用户标识',
    `resolved_user_id` BIGINT NULL COMMENT '解决用户标识',
    `resolved_time` TIMESTAMP NULL COMMENT '解决时间',
    `create_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `version` INT NOT NULL DEFAULT 0 COMMENT '记录版本',
    `delete_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识[0:未删除, 1:已删除]',
    PRIMARY KEY (`id`),
    INDEX `idx_organ_status_type_create_del` (`organ_id`, `feedback_status`, `feedback_type`, `create_time`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_organ_revision_chunk_del` (`organ_id`, `revision_id`, `chunk_id`, (IF(delete_flag = 0, 0, NULL))),
    INDEX `idx_trace_id` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识反馈表';

-- =============================================
-- 10. 本体标注批次表 (knowledge_annotation_batch) · RQ-009
-- 补标复用 knowledge_task 的租约和幂等机制，按机构、修订、目标代次调度。
-- ES 对账后仅在机构、主题、修订、领域、绑定代次、本体来源及版本、目标代次仍匹配时切换生效指针。
-- 旧批次及明细只在确认未生效、无在途任务且超过保留期后清理。
-- =============================================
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

-- =============================================
-- 11. 本体标注明细表 (knowledge_annotation_item) · RQ-009
-- 不存正文，仅存定位与编码。
-- =============================================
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

-- =============================================
-- 12. 直接导入幂等回执 (knowledge_direct_import_receipt) · RQ-009
-- =============================================
CREATE TABLE `knowledge_direct_import_receipt` (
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
