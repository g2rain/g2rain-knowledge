# RQ-009 详细设计（架构评审修订稿）

**状态：二次确认通过；按实施计划进入 P1（ES 版本与 analysis-smartcn 实测锁定）。**

范围仅限 `g2rain-knowledge`、`g2rain-knowledge-app`、`g2rain-deploy`。只读：`g2rain-agent-runtime`、`g2rain-ontology`。

配套：[RQ-009](../requirements/RQ-009-knowledge-hybrid-retrieval.md) · [数据模型](rq-009-data-model.md) · [MySQL](mysql-schema.md) · [混合检索](elasticsearch-hybrid-retrieval.md) · [本体治理](ontology-knowledge-governance.md) · [依赖缺口](rq-009-dependency-gaps.md) · [实施计划](../development/rq-009-implementation-plan.md) · [ADR-009](../decisions/ADR-009-elasticsearch-and-domain-binding.md)

数据与任务以 DDL 为准：绑定载体 **`knowledge_domain`**；投影/补标 **`knowledge_task`（PROCESS / SYNC）**；不采用 `knowledge_ontology_binding` / `knowledge_projection_event`。

---

## 1. 现状与改造影响

当前：MySQL 权威 + Milvus 纯向量 + 人工标签；无 ES、无领域、无本体客户端。

| 仓库 | 影响 |
| --- | --- |
| g2rain-knowledge | 检索抽象、PROCESS 四阶段、SYNC（优先级/版本门禁）、domain/annotation、`OntologyTermProvider`、直接导入、标签显式拒绝与移除、ES 客户端 |
| g2rain-knowledge-app | 去标签；直接导入；默认分类/领域；领域关联本体；独立全文搜索 |
| g2rain-deploy | **含 analysis-smartcn 的 ES 镜像**；全新部署可无 Milvus；存量按路径选择 |
| agent-runtime / ontology | 只读；缺口见依赖清单 |

---

## 2. Elasticsearch 选型（评审修订）

| 项 | 决策 |
| --- | --- |
| 版本 | **P1 实测后锁定**。候选维护线 **8.19.x**（或当时仍接收安全修复的 8.x 最新维护版）。**不**在未验证前冻结已停止常规修复说明的 8.15.x |
| P1 验证清单 | ES 版本维护状态、Java API Client、**analysis-smartcn 同版本安装**、dims=4096、Boot/依赖、许可、磁盘内存、中文/混排/型号/错误码分词样例 |
| 分词 | 官方插件 **analysis-smartcn**（须单独安装，**不是**发行版默认可直接用的内置组件）。deploy：构建含插件镜像；全节点一致；启动后检查插件；插件未就绪禁止依赖 smartcn 的建索引 |
| 融合 | 服务内等权 RRF |
| 向量 | dims=配置维度（4096），cosine；试点 int8_hnsw；启动禁止静默截断 |
| 拓扑 | 共享索引 + 别名；强制 organ/searchable/embedding_profile 过滤 |

配置：`ELASTICSEARCH_URI`、账号、索引别名；全新部署可不设 Milvus；存量路径见 §8。

### ES 文档模型

- `_id` = `{organId}_{knowledgeId}_{revisionId}_{chunkId}`
- 过滤与全文/向量/标注摘要字段同前；`projection_version` 与标注代次用于写入门禁
- 查询不回传正文与向量

---

## 3. 数据库与统一任务

权威见 [rq-009-data-model.md](rq-009-data-model.md)。

### 3.1 优先级与并发

| 任务 | 优先级 |
| --- | --- |
| SYNC / PROJECTION | 高（独立领取额度，防被补标饿死） |
| PROCESS | 普通 |
| SYNC / ANNOTATION | 低（限流） |

活动版本与可见性以 MySQL 复核为准，**立即生效**，不等待 ES。

### 3.2 阶段恢复

PROCESS 恢复时：阶段 `SUCCESS` 必须伴随可验证产物（解析产物、chunk 清单、可复用向量持久化或可重建输入、ES 暂存文档）。仅内存向量不可跳过 embedding。无效则重跑该阶段。

### 3.3 版本门禁

ES 写入对 `projection_version` / 标注字段的 `annotation_generation` 做条件更新或等价校验；低版本不得覆盖高版本。投影字段与标注字段分区更新。

---

## 4. 后端接口与契约

| 接口 | 变更 |
| --- | --- |
| `retrieve` / `answer` | 正式契约无标签字段；**若请求仍带非空 allTagCodes/anyTagCodes → 明确参数错误**（禁止框架忽略后扩大范围）；可选 retrievalMode/degraded/scoreType |
| `POST /knowledge/search` | 全文专用；无模型依赖 |
| `import/direct` | 见 §7 幂等 |
| `import/files` | 旧语义保留 |
| `/knowledge_tag/*` | 删除 |
| 领域 | CRUD + 绑定/解绑 |

降级策略不变（8s 预算；单路降级；本体只关增强）。

---

## 5. 前端

本机构知识以直接导入为主 CTA；默认分类；去标签页；领域「关联本体」；`/knowledge_fulltext`；效果验证展示降级。与后端同版本发布。

---

## 6. 本体增强（分层交付）

| 能力 | 本次 |
| --- | --- |
| 领域绑定、可用性检测、HTTP 适配、批次/明细、补偿降级 | 完整实现 |
| 已知受控术语 resolve | 现有接口验证 |
| 完整正文自动抽词 | **依赖 OntologyTermProvider 可用术语来源；缺口未关不算完整交付** |
| 规则自动比对 | 延后 |

`OntologyTermProvider`：按版本提供获准术语/别名；可替换。无快照时 Provider 空或仅试点集；**禁止**发送正文、读 Ontology 库、改 Ontology 仓。模拟通过 ≠ 增强完整交付。

缓存键：`organ_id` + `domain_id` + `binding_generation` + `ontology_organ_id` + `ontology_code` + `ontology_version_no` + `lang`。

### 多域查询路由

| 场景 | 策略 |
| --- | --- |
| 指定单领域 | 仅该领域本体 |
| 简单模式领域 | 基础混合 |
| 未指定 | 先全局基础混合；再对命中中 top 领域增强（试点最多 **2** 个领域） |
| 多域同本体 | 合并调用 |
| 术语冲突 | 保留原问 |
| 公共知识 | 不复用提供方私有标注 |

---

## 7. 直接导入幂等

| 场景 | 行为 |
| --- | --- |
| 同幂等键重试 | 返回原结果 |
| 同名不同内容 | 不覆盖；提示另建或转更新 |
| 不同名同内容 | 提示重复，不强制合并；不按 SHA 全局禁入 |
| 部分失败 | 只重试失败项 |
| 更新已有主题 | 专用版本入口 |

---

## 8. 标签策略

| 场景 | 处理 |
| --- | --- |
| 新请求 | 无标签参数 |
| 旧请求非空标签条件 | **明确拒绝** |
| 空数组/未传 | 无筛选 |
| 旧模板 tags 列 | 提示模板变更 |
| 历史表 | 回退窗口保留；新 init 不建表；窗口后独立清理 |

---

## 9. 部署与 Milvus

| 场景 | 策略 |
| --- | --- |
| 全新部署 | 仅 ES（含 smartcn 插件镜像） |
| 可停机升级 | 停写 → 全量重建 → 对账验证 → 切换 → 回退窗口 → 退 Milvus |
| 必须在线 | 双写 / 影子 / 灰度 |

存量迁移：**盘点**非 PROCESS 任务后确认迁移方式，禁止直接删除未完成任务。

---

## 10. 跨仓变更清单

deploy：含 smartcn 的 ES 镜像、插件检查、全新可无 milvus。app：去标签、导入、领域、全文页。只读仓：见依赖缺口。

---

## 11. 二次评审门禁

本修订吸收架构评审意见并已二次确认。后续按 [实施计划](../development/rq-009-implementation-plan.md) 推进；P1 以 `g2rain-deploy` 中 `g2rain/elasticsearch-smartcn:8.19.26` 与 `validate-p1-es.sh` 实测锁定。
