package com.g2rain.knowledge.client.ontology;

import java.util.List;

/**
 * 只读 Ontology semantic 适配。禁止发送正文/自由问题；失败必须可降级。
 */
public interface OntologySemanticClient {

    OntologyAvailability checkAvailable(Long ontologyOrganId, String ontologyCode, String lang);

    /**
     * 解析已知 mentions（最多 5 个）。失败返回空列表，不抛到主流程。
     */
    List<ResolvedMention> resolve(Long ontologyOrganId, String ontologyCode, String lang, List<String> mentions);

    default List<ResolvedMention> resolveVersion(Long organId, String code, String lang,
                                                  int versionNo, List<String> mentions) {
        return List.of();
    }
}