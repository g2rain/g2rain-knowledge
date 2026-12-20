package com.g2rain.knowledge.ontology;

import java.util.List;

public record OntologyTermSnapshot(
    OntologyTermSnapshotKey key,
    String checksum,
    List<OntologyTerm> terms
) {
    public boolean isEmpty() {
        return terms == null || terms.isEmpty();
    }
}
