package com.g2rain.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Retrieval result; false means no valid active evidence was found. */
@Getter
@Setter
@Schema(description = "知识检索结果")
public class KnowledgeRetrieveVo {
    private boolean answerable;
    private String traceId;
    private String reasonCode;
    @Schema(description = "实际检索模式：HYBRID / LEXICAL / VECTOR")
    private String retrievalMode;
    @Schema(description = "是否发生通道降级")
    private boolean degraded;
    @Schema(description = "降级原因码，如 EMBEDDING_UNAVAILABLE / LEXICAL_UNAVAILABLE")
    private String degradationReason;
    @Schema(description = "分数类型：RERANK / RRF / VECTOR / LEXICAL")
    private String scoreType;
    private List<KnowledgeEvidenceVo> sources;
}
