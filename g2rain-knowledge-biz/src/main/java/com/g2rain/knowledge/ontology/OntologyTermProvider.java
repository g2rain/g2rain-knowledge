package com.g2rain.knowledge.ontology;

import java.util.List;
import java.util.Optional;

/**
 * 可替换术语来源。无快照时返回 empty，完整自动抽词不算本期完整交付。
 */
public interface OntologyTermProvider {

    Optional<OntologyTermSnapshot> snapshot(OntologyTermSnapshotKey key);

    /**
     * 从受控术语集中做最长匹配抽取 mentions（不把整句发给 Ontology）。
     */
    List<String> extractMentions(OntologyTermSnapshot snapshot, String text);
}
