# RQ-009 实施计划（P1–P7 · 评审修订）

前置：详细设计二次确认已通过，见 [rq-009-detailed-design.md](../architecture/rq-009-detailed-design.md)。**当前阶段：P5（进行中）。** 模型：`knowledge_domain` + PROCESS/SYNC。

P1 部署落点（`g2rain-deploy`）：`elasticsearch/Dockerfile`（analysis-smartcn）、默认镜像 `g2rain/elasticsearch-smartcn:8.19.26`、插件健康检查、`init-knowledge-index.sh` 插件门禁、`validate-p1-es.sh`、全新部署 override 示例。

P2 代码落点：`KnowledgeDomain*`、默认资源 `KnowledgeDefaultResourceService`、任务列扩展与 `lease_generation` fencing、`KnowledgeTaskClaimService` 配额领取、`ProjectionWriteGate`、`ProcessStageArtifactValidator`；调度器默认关闭（`g2rain.knowledge.tasks.scheduler.enabled`）。

P3 代码落点（已完成）：`POST /knowledge_item/import/direct` + 幂等回执；`KnowledgeTagRequestGuard`（T12）；`/knowledge_tag` 下线；ES 客户端（`g2rain.knowledge.elasticsearch.enabled`）与入库（启用时写 ES，否则仍写 Milvus）。

P4 代码落点（已完成）：ES 混合检索 / `POST /knowledge/search`；Embedding 故障降级（T10）；发布时 ES `searchable` 切换；前端全文页、去标签、直接导入主 CTA。

P5 代码落点：领域 CRUD + 绑/解绑；`OntologyTermProvider`（默认可空）+ 只读 semantic 适配；标注批次 PENDING 补偿；查询增强失败回退原问；前端「业务领域 / 关联本体」。完整正文自动抽词依赖正式术语快照，缺口未关不算完整交付。

允许修改：`g2rain-knowledge`、`g2rain-knowledge-app`、`g2rain-deploy`。只读：`g2rain-agent-runtime`、`g2rain-ontology`。

## 阶段与验收

| 阶段 | 主要内容 | 完成标准 |
| --- | --- | --- |
| P1 | ES 基础设施；**版本与 analysis-smartcn 插件实测锁定**；账号、模板、健康检查（含插件）、Nacos/env | 4096 维向量 + 中文全文检索实测通过；插件缺失时建索引失败可观测 |
| P2 | 数据模型/codegen、默认分类与领域、**统一任务框架**（优先级、租约、阶段产物恢复、投影版本门禁） | 库表与任务可靠性测试通过（含 T07/T08/T14） |
| P3 | 直接导入与幂等、标签显式拒绝与移除、ES 索引构建与入库 | 完整入库链路通过（T12/T13/T16） |
| P4 | 混合检索、独立搜索、故障降级、前端改造 | **无 Ontology 亦可作为完整知识库产品使用**（T01/T10） |
| P5 | 领域绑定、OntologyTermProvider、标注批次、查询增强、补偿降级 | 本体异常不影响主流程（T02–T06）；完整抽词按缺口诚实验收 |
| P6 | 全新/停机/在线迁移路径、集成与并发性能、回退 | 一致性与回退验证（T09/T11/T15） |
| P7 | 文档、部署脚本、验收记录 | 交付条件 |

**P4 门禁：** 即使未部署 Ontology，Knowledge 必须可独立完成导入、审核、发布、混合检索、全文搜索与问答。

## 关键实现落点

- 检索抽象与 ES/Milvus 适配；PROCESS 四阶段与产物校验；SYNC 高低优先级领取。
- `OntologyTermProvider` + 只读 semantic 客户端；领域绑定；annotation 批次。
- `import/direct` 幂等键；retrieve/answer **非空标签条件明确拒绝**。
- deploy：含 smartcn 的 ES 镜像；全新部署可无 Milvus。

## 部署路径

| 场景 | 策略 |
| --- | --- |
| 全新 | 仅 ES |
| 可停机 | 停写 → 全量重建 → 验证 → 切换 → 回退窗口 → 退 Milvus |
| 必须在线 | 双写 / 影子 / 灰度 |

优先交付全新与停机路径。

## 迁移 runbook 摘要

1. 备份；确认停写或在线路由。
2. **盘点**非 PROCESS 任务 → 确认迁移/转义方式（禁止直接删未完成任务）→ 跑 core 脚本。
3. 新服务接管；按路径启用 SYNC。
4. finalize；观察期后清标签表；再退 Milvus（若适用）。

## 关键验收用例（最低集）

| 编号 | 场景 | 预期 |
| --- | --- | --- |
| T01 | 无 Ontology 冷启动 | 正常启动 |
| T02 | 已绑定但本体不存在 | 可导入发布问答 |
| T03 | 本体长期不可用 | 无重试风暴 |
| T04 | 本体恢复 | 自动补标，不重复向量化 |
| T05 | 本体 A→B→A | 历史任务不能重新生效 |
| T06 | 加工中切换领域 | 旧领域标注失效 |
| T07 | 两实例同时领取 | 仅有效租约提交 |
| T08 | 投影乱序完成 | 旧版本不覆盖新版本 |
| T09 | 撤权但 ES 未同步 | 立即禁止跨机构访问 |
| T10 | Embedding 不可用 | 全文搜索正常 |
| T11 | ES 整体不可用 | 明确依赖故障 |
| T12 | 旧客户端非空标签 | **明确拒绝，禁止静默扩大范围** |
| T13 | 并发首次导入 | 默认分类/领域不重复 |
| T14 | 大量补标期间发布 | 发布不被低优先级饿死 |
| T15 | 旧版任务迁移 | 不丢失未完成任务 |
| T16 | 同导入请求重复提交 | 不重复创建主题 |

命令：后端 `mvn clean verify`；前端 `npm run build`。禁止真实客户数据与生产破坏性变更。
