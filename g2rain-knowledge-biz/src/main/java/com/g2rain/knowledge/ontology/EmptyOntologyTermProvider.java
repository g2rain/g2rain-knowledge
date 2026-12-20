package com.g2rain.knowledge.ontology;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 默认 Provider：无正式术语快照。绑定与可用性检测仍可用，自动增强待补偿。
 */
@Component
public class EmptyOntologyTermProvider implements OntologyTermProvider {

    @Override
    public Optional<OntologyTermSnapshot> snapshot(OntologyTermSnapshotKey key) {
        return Optional.empty();
    }

    @Override
    public List<String> extractMentions(OntologyTermSnapshot snapshot, String text) {
        return ControlledOntologyTermMatcher.extract(snapshot, text);
    }
}
