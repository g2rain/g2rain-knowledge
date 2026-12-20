package com.g2rain.knowledge.service;

import com.g2rain.knowledge.dao.po.KnowledgeCategoryPo;
import com.g2rain.knowledge.dao.po.KnowledgeDomainPo;

/**
 * 机构默认领域与默认分类：按 is_default 识别，不按名称认领；并发下不双建。
 */
public interface KnowledgeDefaultResourceService {

    KnowledgeDomainPo ensureDefaultDomain(Long organId);

    KnowledgeCategoryPo ensureDefaultCategory(Long organId);

    void assertMutableCategory(KnowledgeCategoryPo category);

    void assertMutableDomain(KnowledgeDomainPo domain);
}
