-- RQ-009 收紧领域及任务主题约束。仅在旧写入端全部退出、回退窗口结束后停写执行。
-- 确认所有机构已由迁移或新服务初始化默认领域；invalid_domain_count 必须为 0。
-- 不删除历史标签数据。回退到旧写入端前须先将 domain_id 和任务 knowledge_id 改回可空，隔离 SYNC 任务。
UPDATE knowledge_item i
JOIN knowledge_domain d ON d.organ_id = i.organ_id AND d.is_default = 1 AND d.delete_flag = 0
SET i.domain_id = d.id, i.update_time = i.update_time
WHERE i.domain_id IS NULL;

UPDATE knowledge_task t
JOIN knowledge_revision r ON r.organ_id = t.organ_id AND r.id = t.revision_id
SET t.knowledge_id = r.knowledge_id, t.update_time = t.update_time
WHERE t.knowledge_id IS NULL;

-- 未关联修订或跨机构的旧任务不得通过收紧检查。
SET @rq009_bad_tasks = (
    SELECT COUNT(*) FROM knowledge_task t
    LEFT JOIN knowledge_revision r ON r.organ_id = t.organ_id AND r.id = t.revision_id
    LEFT JOIN knowledge_item i ON i.organ_id = t.organ_id AND i.id = t.knowledge_id
    WHERE t.knowledge_id IS NULL OR i.id IS NULL
       OR (t.revision_id IS NOT NULL AND (r.id IS NULL OR r.knowledge_id <> t.knowledge_id))
);

-- 若有缺失、跨机构或引用已删除领域的活动主题，拒绝执行收紧操作。
-- 在独立连接中运行。临时表的主键冲突使迁移工具报告错误，条件 DDL 即使在继续执行模式下也不会生效。
CREATE TEMPORARY TABLE rq009_domain_guard (invalid_count BIGINT NOT NULL PRIMARY KEY);
INSERT INTO rq009_domain_guard VALUES (0);
SET @rq009_invalid = (
    SELECT COUNT(*)
    FROM knowledge_item i
    LEFT JOIN knowledge_domain d ON d.organ_id = i.organ_id AND d.id = i.domain_id
    WHERE d.id IS NULL OR (i.delete_flag = 0 AND d.delete_flag <> 0)
);
SELECT @rq009_invalid AS invalid_domain_count, @rq009_bad_tasks AS invalid_task_count;
SET @rq009_invalid = @rq009_invalid + @rq009_bad_tasks;
INSERT INTO rq009_domain_guard VALUES (IF(@rq009_invalid = 0, 1, 0));
SET @rq009_ddl = IF(@rq009_invalid = 0,
    'ALTER TABLE `knowledge_item` MODIFY COLUMN `domain_id` BIGINT NOT NULL COMMENT ''所属业务领域，服务校验同机构，未指定时填默认领域''',
    'SELECT ''RQ-009: invalid knowledge_item.domain_id'' AS migration_error');
PREPARE rq009_finalize FROM @rq009_ddl;
EXECUTE rq009_finalize;
DEALLOCATE PREPARE rq009_finalize;
DROP TEMPORARY TABLE rq009_domain_guard;

SET @rq009_ddl = IF(@rq009_invalid = 0,
    'ALTER TABLE `knowledge_task` MODIFY COLUMN `knowledge_id` BIGINT NOT NULL COMMENT ''知识主题标识''',
    'SELECT ''RQ-009: invalid domain or task'' AS migration_error');
PREPARE rq009_finalize FROM @rq009_ddl;
EXECUTE rq009_finalize;
DEALLOCATE PREPARE rq009_finalize;
