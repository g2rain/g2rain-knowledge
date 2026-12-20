package com.g2rain.knowledge.service;

import com.g2rain.knowledge.dao.po.KnowledgeAnnotationBatchPo;

/**
 * 本体标注：快照缺失或本体故障时写入 PENDING 批次并降级，不阻断基础入库。
 */
public interface KnowledgeAnnotationService {

    /**
     * 尝试为修订创建/更新标注批次。返回批次；简单模式返回 null。
     */
    KnowledgeAnnotationBatchPo annotateOrDefer(Long revisionId);

    boolean isOntologyMode(Long domainId);
}
