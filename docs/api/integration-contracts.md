# 接口与集成契约

> **RQ-009 目标契约（待编码生效）。** 迁移前现网仍可能接受标签筛选；齐套升级后下列「无标签」契约为唯一有效版本。详见 [rq-009-detailed-design.md](../architecture/rq-009-detailed-design.md)。

## Agent Runtime 检索接口

```http
POST /knowledge/retrieve
```

契约版本为 `v1`（RQ-009 起请求体**不再包含**标签字段）。请求必须携带可被 `PrincipalContext` 解析的受信服务身份、`organ_id` 和 trace；`organ_id` 由该上下文派生，不接受请求体传入。Agent Runtime 只能调用检索用例，不能调用运营管理命令。

```json
{
  "query": "会员退款多久到账？",
  "topK": 5,
  "includePublic": false
}
```

| 字段 | 规则 |
| --- | --- |
| `query` | 必填，去除首尾空白后不得为空；最大长度由服务配置限制 |
| `topK` | 可选，默认值与最大值由服务配置控制，超出最大值直接拒绝 |
| `includePublic` | 可选 Boolean；缺省 / null / false 仅本机构；true 时额外召回 `visibility=PUBLIC` 的跨机构活动版本（RQ-008） |

**标签：** 正式契约不含 `allTagCodes` / `anyTagCodes`。若旧客户端仍提交且**任一数组非空**，服务必须返回明确参数错误，**禁止**因忽略未知字段而按无筛选执行（避免检索范围被悄悄扩大）。未传或空数组视为无标签筛选。调用方不得传入 `organ_id`、revision、索引名、ES/Milvus DSL、模型、分数阈值或本地文件定位。模式与本体由主题所属领域绑定决定，请求体不传模式或本体编码。

响应仅返回可引用的已发布证据：

```json
{
  "answerable": true,
  "trace_id": "trace_xxx",
  "retrieval_mode": "HYBRID",
  "degraded": false,
  "score_type": "RERANK",
  "sources": [{
    "knowledge_id": "20001",
    "revision_id": "30088",
    "chunk_id": "900123",
    "content": "退款将在 1—3 个工作日原路退回。",
    "title": "退款政策",
    "section": "退款到账时间",
    "page": 3,
    "version": "3.0",
    "citation": "退款政策 v3.0，第 3 页",
    "score": 0.92
  }]
}
```

可选字段：`retrieval_mode`（HYBRID / LEXICAL / VECTOR）、`degraded`、`degradation_reason`、`score_type`（RERANK / RRF / VECTOR 等）。`answerable=true` 仅表示存在通过组织隔离、MySQL 活动 revision、证据策略和引用完整性校验的候选。无有效证据时返回 HTTP 200 与 `answerable=false`、`reason_code=NO_EVIDENCE`。

| 情况 | 协议语义 |
| --- | --- |
| 请求参数不合法或缺少可信主体 | 使用 G2rain 统一参数/鉴权错误 |
| 没有通过校验的证据 | HTTP 200，`answerable=false`，`reason_code=NO_EVIDENCE` |
| Embedding、ES 两路、Rerank 或必要 MySQL 复核超出预算或不可用 | HTTP 503；不得伪装为“无知识”。单路成功且过门槛时可降级返回（见详细设计） |
| 候选仅来自旧版本、跨组织或无法引用的 chunk | 丢弃；若无剩余证据按 `NO_EVIDENCE` |

端到端时间预算由 `RETRIEVE_TOTAL_TIMEOUT_MS` 配置。契约测试覆盖有效证据、无证据、旧版本、跨组织、依赖超时、降级与引用定位（不再覆盖标签筛选）。

## 知识问答接口

```http
POST /knowledge/answer
```

请求继承检索字段（无标签），并可选择服务端固定模板：

```json
{
  "query": "会员退款多久到账？",
  "topK": 5,
  "templateCode": "CUSTOMER_SERVICE",
  "includePublic": false
}
```

`templateCode` 只用于从当前机构的 `knowledge_answer_template` 中获取 `ACTIVE` 回复模板；省略时用 `DEFAULT`。服务先完成组织与活动版本复核及混合检索；只有仍有有效证据才调用 chat completions。没有证据时不调用模型。

## 独立全文搜索（RQ-009）

```http
POST /knowledge/search
```

`query`、`includePublic`、`pageSize`（默认 10，上限 50）、`cursor`。不调用 Embedding、Rerank 或生成模型。返回按主题聚合的 `items`、`hasMore`、`nextCursor`。详见混合检索方案 §4.1。

## 运营管理接口边界

| 用例 | 建议命令或查询 | 关键规则 |
| --- | --- | --- |
| 知识主题 | 创建、分页、详情；直接导入 | `knowledge_key` 机构内唯一；归属 `domain_id`；默认领域/分类 |
| 业务领域 | 领域 CRUD；绑定/解绑已发布本体 | 一机构多领域；默认领域不可删停；绑定递增 `binding_generation` |
| 草稿版本 | 创建 revision、上传、编辑 FAQ、状态 | 已发布不可直接改；乐观锁；**不再编辑标签** |
| 处理任务 | 审核后 `PROCESS`；系统入队 `SYNC` | 未审核不得 PROCESS；投影任务不可用户取消 |
| 审核 | 提交、通过、拒绝 | 只审原始文件/FAQ；通过后 `APPROVED` 才可 PROCESS |
| 发布 | 发布、回滚；投影对账 | CAS 活动 revision；同事务入队 PROJECTION |
| 反馈 | 创建、查询、处理 | 修正不直接覆盖已发布 revision |

**已移除：** 标签字典及一切标签筛选/写入入口。管理接口不暴露 ES/Milvus 内部名、存储路径或通用 CRUD 写契约。

## 外部依赖

| 依赖 | 契约边界 |
| --- | --- |
| Docling Serve | FILE 经 `POST /v1/chunk/hybrid/file`；见 [docling-serve-chunk-v1.29.md](docling-serve-chunk-v1.29.md)。FAQ 不调用 Serve |
| Embedding / Rerank / Chat | Model Nexus；不可绕过租户与活动版本 |
| Elasticsearch | RQ-009 目标投影；强制机构与 searchable 过滤 |
| Milvus | 迁移前/过渡期投影；退出后移除 |
| g2rain-ontology | 只读 semantic API；缺口见 [rq-009-dependency-gaps.md](../architecture/rq-009-dependency-gaps.md) |
