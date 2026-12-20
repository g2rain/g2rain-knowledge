# RQ-009 数据模型说明（已冻结 · 评审补充）

本文冻结与 [`scripts/g2rain-knowledge.sql`](../../scripts/g2rain-knowledge.sql) 及 RQ-009 migrations 一致的数据与任务语义。产品范围见 [RQ-009](../requirements/RQ-009-knowledge-hybrid-retrieval.md)；执行规则补充见 [详细设计](rq-009-detailed-design.md)。

**不采用**独立表 `knowledge_projection_event`；投影与补标均走增强后的 `knowledge_task`。

## 1. 核心实体

| 实体 | 要点 |
| --- | --- |
| `knowledge_domain` | 一机构多领域；默认领域 `is_default=1`；`ontology_code` 空=简单模式；`binding_generation` 绑/解绑/换来源/换语言递增 |
| `knowledge_category` | 默认分类 `is_default=1`；不按名称认领用户数据；禁止删停默认记录 |
| `knowledge_item` | 必填 `domain_id`（同机构）；`projection_version` 与 SYNC/PROJECTION 入队同事务递增 |
| `knowledge_revision` | `annotation_generation` 为目标代次；`active_annotation_batch_id` 为对账通过后的生效批次 |
| `knowledge_annotation_batch` / `_item` | MySQL 标注权威；item 用 `annotation_fingerprint` 去重；`relation_source` 区分 EXPLICIT/INFERRED |
| `knowledge_task` | 见第 2–3 节 |

ES 投影携带 `domain_id`、`binding_generation`、`ontology_code`、`ontology_version`、`annotation_generation`、`projection_version` 及编码摘要字段。

## 2. PROCESS 阶段机

审核通过后创建一行 `task_type=PROCESS`：

1. 新任务必须将四阶段 **显式设为 `PENDING`**。
2. `parse_status` → 写 chunk 与解析产物。
3. `embedding_status` 与 `annotation_status` 可并行；简单模式标注 `SKIPPED`；本体故障不阻断基础索引成功路径。
4. `index_status` → ES（或约定路径下的双写）暂存，`searchable=false`，核对集合与哈希。
5. 必选阶段 SUCCESS/SKIPPED 后进入 `READY_TO_PUBLISH`。

### 2.1 CHECK 与 NULL

MySQL 中 `NULL IN (...)` 为 UNKNOWN，不判违 CHECK。旧迁移行阶段可为 NULL（未知）；**新 PROCESS 必须 PENDING**。恢复时禁止把 NULL 当成功。

### 2.2 阶段恢复与产物

重启或重领时：阶段 `SUCCESS` 仅表示历史记录，必须校验产物存在且有效（解析目录、chunks、可复用向量的持久化形态或可重建输入、ES 暂存文档）。**仅存在于内存的向量不能跳过 embedding。** 无效则重跑该阶段。

## 3. SYNC 与优先级

| sync_type | 唯一性 | 优先级 | 行为 |
| --- | --- | --- | --- |
| `PROJECTION` | `(organ_id, knowledge_id, projection_version)` | **高** | 独立领取额度；权威状态幂等写 ES；不可用户取消 |
| `ANNOTATION` | `(organ_id, revision_id, annotation_generation)` | **低** | 限流补标；再经投影更新标注字段 |

PROCESS 优先级为普通。大量补标不得阻塞可见性/发布投影（验收 T14）。

### 3.1 版本门禁

写 ES 时拒绝更低 `projection_version` 覆盖更高版本；标注字段按 `annotation_generation` 同样门禁。投影元数据与标注摘要分区更新，避免乱序任务互盖。

MySQL 活动版本与可见性复核**立即生效**，不依赖 ES 已同步（T09）。

## 4. 多域检索与增强

见详细设计路由表。未指定领域：先基础混合，再对命中主题所属领域中相关性最高者增强（试点最多 2 个领域）。术语冲突保留原问。公共知识不复用提供方私有标注。

## 5. 两阶段存量迁移

| 脚本 | 作用 |
| --- | --- |
| [`2026-12-18-rq009-core-tables.sql`](../../scripts/migrations/2026-12-18-rq009-core-tables.sql) | 建 domain/annotation；改 category/item/revision/task；种子默认资源；回填；非 PROCESS 守卫失败停跑；回退期保留标签表 |
| [`2026-12-18-rq009-finalize-domain.sql`](../../scripts/migrations/2026-12-18-rq009-finalize-domain.sql) | 收紧 `domain_id` / `knowledge_id` NOT NULL |

- 迁移前**盘点**非 PROCESS 任务，确认业务状态与迁移方式；**禁止直接删除未完成任务**。
- 种子领域可用 `organ_id` 作迁移主键；运行期仍 IdGenerator。
- 早期草案表（如 `knowledge_ontology_binding`）须人工核查。

## 6. 标签与契约

目标 init 与新 API 无标签表/字段。旧请求非空标签条件 → **明确参数错误**。回退窗口保留物理表；窗口后独立清理。
