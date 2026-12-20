# RQ-009 跨仓库依赖与接口缺口

只读仓不得修改。缺口在 Knowledge 侧降级或分层验收；**不阻塞**简单模式与 P4 门禁。

| ID | 仓库 | 缺口 | Knowledge 侧应对 | 验收 |
| --- | --- | --- | --- | --- |
| DEPX-001 | g2rain-ontology | 无完整已发布术语快照；manifest/browse 截断；resolve 仅接受已提取 mentions | 引入可替换 **`OntologyTermProvider`**；无快照时 Provider 空/试点受控集；**完整正文自动抽词不算本期完整交付**；已知术语 resolve 可验证适配器 | 分层验收；模拟 ≠ 完整增强 |
| DEPX-002 | g2rain-ontology | 缺稳定跨机构来源证明 | 仅确认来源的标注加分；公共知识不展示提供方私有标注 | 同名本体隔离 |
| DEPX-003 | g2rain-ontology | 无知识自动标注专用接口 | 抽词依赖 TermProvider；命中后 `resolve`；不改 ontology | PROCESS/ANNOTATION |
| DEPX-004 | g2rain-ontology | 规则自动比对不足 | 延后；仅证据检查；不调 validate/probe | — |
| DEPX-005 | g2rain-deploy | 未部署 ontology；须提供含 **analysis-smartcn** 的 ES 镜像 | 简单模式零 Ontology；ES 插件与版本 P1 锁定 | 插件检查 + 冷启动 |
| DEPX-006 | g2rain-agent-runtime | 无直接检索代码 | 保持证据字段；标签拒绝策略由 Knowledge 契约保证 | MCP schema 盘点 |
| DEPX-007 | 外部 MCP/Studio | 可能仍带标签 | 齐套升级；**非空标签明确拒绝**（T12） | 上线清单 |

相关：[详细设计](rq-009-detailed-design.md) · [数据模型](rq-009-data-model.md) · [RQ-009](../requirements/RQ-009-knowledge-hybrid-retrieval.md)
