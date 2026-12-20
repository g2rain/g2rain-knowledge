# MySQL 数据模型

权威 DDL 位于 [`scripts/g2rain-knowledge.sql`](../../scripts/g2rain-knowledge.sql)（RQ-009 目标结构，仅用于首次初始化，会 `DROP` 并重建本库表，禁止在已有业务数据环境重复执行）。存量库使用 [`scripts/migrations/`](../../scripts/migrations/) 下的 RQ-009 升级脚本，见 [RQ-009 数据模型说明](rq-009-data-model.md)。

模型遵循 G2rain MySQL 规范：`organ_id` 为机构/租户隔离键，服务生成 `BIGINT` 主键，通用审计列为 `create_time`、`update_time`、`version` 与 `delete_flag`，不使用物理外键。含 `delete_flag` 的索引统一使用函数键 `(IF(delete_flag = 0, 0, NULL))`。MySQL 8.0.13+；8.0.16 之前 CHECK 不强制执行，**服务层必须校验相同业务不变量**。

迁移前行为（Milvus + 人工标签）见 [milvus-design.md](milvus-design.md) 与历史需求文档；本文描述 **RQ-009 目标结构**。

## 实体关系

```mermaid
erDiagram
  KNOWLEDGE_DOMAIN ||--o{ KNOWLEDGE_ITEM : owns
  KNOWLEDGE_CATEGORY ||--o{ KNOWLEDGE_ITEM : classifies
  KNOWLEDGE_ITEM ||--o{ KNOWLEDGE_REVISION : versions
  KNOWLEDGE_ITEM ||--o{ KNOWLEDGE_TASK : tasks
  KNOWLEDGE_REVISION ||--o{ KNOWLEDGE_CHUNK : manifests
  KNOWLEDGE_REVISION ||--o{ KNOWLEDGE_ANNOTATION_BATCH : annotates
  KNOWLEDGE_ANNOTATION_BATCH ||--o{ KNOWLEDGE_ANNOTATION_ITEM : details
  KNOWLEDGE_ITEM ||--|| KNOWLEDGE_RELEASE : selects
  KNOWLEDGE_REVISION ||--o{ KNOWLEDGE_FEEDBACK : evaluates
```

## 表职责

| 表 | 职责 |
| --- | --- |
| `knowledge_category` | 组织级扁平运营分类；`is_default=1` 标识系统默认分类；不承担权限、隔离或本体绑定 |
| `knowledge_domain` | 机构内业务领域；可多个；每机构唯一默认领域；`ontology_code` 空为简单模式，非空为本体模式；`binding_generation` 在绑/解绑/换来源/换语言时递增 |
| `knowledge_item` | 知识主题；必属一个同机构 `domain_id`；`projection_version` 在业务变更与 SYNC/PROJECTION 入队同事务递增；目标结构无 `tags_json` |
| `knowledge_revision` | 内容版本；含 `embedding_profile`/`embedding_model`、`annotation_generation`、`active_annotation_batch_id` |
| `knowledge_chunk` | 切片清单，不存正文；`id` 作为检索投影 `chunk_id` |
| `knowledge_task` | 统一加工与增量同步：`PROCESS`（四阶段）或 `SYNC`（`PROJECTION` / `ANNOTATION`）；统一租约与幂等；不承载发布裁决 |
| `knowledge_release` | 每主题活动 revision 指针 |
| `knowledge_answer_template` | 机构级回复模板 |
| `knowledge_feedback` | 反馈与修正线索 |
| `knowledge_annotation_batch` | 本体标注批次权威；ES 仅投影摘要 |
| `knowledge_annotation_item` | 标注明细（编码与定位，不存正文） |

**目标结构不再包含** `knowledge_tag` 与独立投影事件表 `knowledge_projection_event`。存量升级回退窗口内可暂时保留标签表与 `tags_json`，见迁移说明。

## 领域与模式

- 一机构可多个领域；主题必挂一个领域，未指定时填默认领域（`is_default=1`）。
- 领域 `ontology_code` 为空 → 该领域下知识走简单模式（PROCESS 跳过或 SKIPPED 标注阶段）。
- 领域绑定已发布本体 → 本体模式；标注与查询增强使用该领域的编码、来源机构、语言与 `binding_generation`。
- 领域与分类均非权限边界；隔离仍靠 `organ_id`、发布状态与可见性。

## 统一任务模型

| 类型 | 行为 |
| --- | --- |
| `PROCESS` | 每次版本加工一行；`revision_id` 必填；`parse_status`（含切片）、`embedding_status`、`annotation_status`、`index_status`；新任务四阶段显式初始化为 `PENDING`；简单模式标注阶段 `SKIPPED` |
| `SYNC` + `PROJECTION` | 每个主题投影版本一行；事务内递增 `knowledge_item.projection_version` 并入队；不可用户取消；按 **当前 MySQL 权威状态** 幂等写 ES，拒绝迟到低版本 |
| `SYNC` + `ANNOTATION` | 每个修订目标标注代次一行；本体故障时允许 PROCESS 基础成功后后台补标；完成后经投影同步更新 ES 标注字段，对账后切换 `active_annotation_batch_id` |

发布、回滚、下线仍由业务事务裁决活动指针；投影同步只反映权威状态。详细状态机、CHECK 与 NULL 语义见 [rq-009-data-model.md](rq-009-data-model.md)。

## 检索与发布查询约束

检索投影（目标为 Elasticsearch，迁移期可双写 Milvus）中的 `searchable` 等标量是 `knowledge_release.active_revision_id` 与可见性的派生。检索必须按 `organ_id`、未删除、活动 revision 与原文哈希复核候选；投影层不具备发布裁决权。

人工发布：校验目标 revision 已完成加工与索引核对 → 准备投影可查 → 短事务 CAS 切换 `active_revision_id` → 同事务入队 `SYNC/PROJECTION` → 异步关闭旧版本。异常时以 MySQL 活动版本复核兜底。

Worker 领取 `PENDING` 且 `available_time` 已到的任务，写入租约与 `lease_generation`；过期可重领，过期执行者不得覆盖更新代次的结果。

权威内容顺序：`DRAFT → REVIEWING → APPROVED → PROCESS → READY_TO_PUBLISH → 人工发布`。审核只针对源文件/FAQ；审核通过前不得调用本体或写入检索投影。见 [DEV-001](deviations.md)。

## 标签（迁移遗留）

RQ-009 目标 API 与 init 库 **无人工标签**。旧请求若仍携带非空 `allTagCodes` / `anyTagCodes`，服务须**明确参数错误**，禁止因忽略未知字段而扩大检索范围。存量库在回退窗口内可保留 `knowledge_tag` / `tags_json`，新服务不读写；观察期结束后另脚本清理。不把历史标签自动转为分类、领域或本体概念。
