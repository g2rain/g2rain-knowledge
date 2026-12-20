package com.g2rain.knowledge.client.ontology;

public record ResolvedMention(
    String mention,
    String preferredName,
    String elementCode,
    String elementKind,
    String matchStrategy,
    boolean deprecated
) {
}
