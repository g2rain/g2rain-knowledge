# 架构决策记录

尚未登记独立 ADR 文件。以下决定已作为当前设计基线，需要在实现选择变化时建立单独 ADR：

- MySQL 是知识元数据与发布状态的权威来源；检索投影（现网 Milvus，RQ-009 目标 Elasticsearch）可重建。
- 本地持久化磁盘保存原文件与解析产物，不引入 MinIO、OSS 或 RAGFlow。
- Docling、Embedding、Rerank 和向量/全文索引是内部/外部依赖，不向 Agent Runtime 直接暴露。
- 发布前完成索引；首期仅支持人工同步发布，并以 MySQL 活动 revision 作为唯一权威。
- **RQ-009（已冻结）：** 本体绑定载体为 `knowledge_domain`（一机构多领域）；投影与补标走统一 `knowledge_task`（PROCESS / SYNC），不设 `knowledge_projection_event`；目标结构移除人工标签。详见 [ADR-009](ADR-009-elasticsearch-and-domain-binding.md) 与 [rq-009-data-model.md](../architecture/rq-009-data-model.md)。
