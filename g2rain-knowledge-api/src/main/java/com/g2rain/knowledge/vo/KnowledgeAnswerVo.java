package com.g2rain.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Schema(description = "知识问答结果")
public class KnowledgeAnswerVo {
    private boolean answerable;
    private String traceId;
    private String reasonCode;
    @Schema(description = "实际检索模式：HYBRID / LEXICAL / VECTOR")
    private String retrievalMode;
    @Schema(description = "是否发生通道降级")
    private boolean degraded;
    @Schema(description = "降级原因码")
    private String degradationReason;
    @Schema(description = "分数类型：RERANK / RRF / VECTOR / LEXICAL")
    private String scoreType;
    private String answer;
    private List<KnowledgeEvidenceVo> sources;
}
