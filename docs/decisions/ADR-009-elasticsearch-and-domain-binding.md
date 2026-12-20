# ADR-009：Elasticsearch 混合检索与领域级本体绑定

- **状态：** 已接受；2026-12-18 架构评审修订后二次确认通过，进入 P1
- **日期：** 2026-12-18

## 背景

Knowledge 现网以 Milvus 做纯向量投影，并用人工标签缩小检索范围。RQ-009 要求统一全文与向量、可选本体增强、直接导入。

## 决策

1. **检索投影**采用 Elasticsearch（维护中的 8.x，P1 实测锁定；候选 8.19.x）。中文分词使用官方插件 **analysis-smartcn**（须镜像内安装并校验，非「发行版默认可直接用」）。服务内等权 RRF；dense_vector 4096。迁移完成后退出 Milvus；**全新部署可不引入 Milvus**。
2. **本体绑定载体**为 `knowledge_domain`（一机构多领域）。不采用机构级 `knowledge_ontology_binding`。
3. **投影与补标**走 `knowledge_task`：PROCESS / SYNC（PROJECTION 高优先级、ANNOTATION 低优先级）。不采用 `knowledge_projection_event`。ES 写入具备投影版本/标注代次门禁。
4. **标签**：目标 API 删除字段，但对旧请求**非空标签条件显式拒绝**，禁止静默扩大检索范围；物理表可回退窗口保留。
5. **本体增强分层**：领域绑定与适配完整交付；完整正文自动抽词依赖可替换 `OntologyTermProvider`；无正式术语快照前不算完整增强交付。
6. **权威边界**：MySQL 裁定权限与活动版本；ES 可重建。

## 后果

- deploy 须维护含 smartcn 的 ES 镜像与插件检查。
- P1 须完成版本锁定实测，不得沿用已停止常规修复的版本假设。
- 开源部署优先「仅 ES」与「停机迁移」，在线双写为可选高成本路径。

## 参考

- [rq-009-detailed-design.md](../architecture/rq-009-detailed-design.md)
- [rq-009-data-model.md](../architecture/rq-009-data-model.md)
- [elasticsearch-hybrid-retrieval.md](../architecture/elasticsearch-hybrid-retrieval.md)
