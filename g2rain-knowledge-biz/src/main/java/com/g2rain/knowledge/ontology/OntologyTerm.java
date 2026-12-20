package com.g2rain.knowledge.ontology;

import java.util.List;

public record OntologyTerm(
    String elementCode,
    String elementKind,
    String preferredName,
    List<String> aliases
) {
}
