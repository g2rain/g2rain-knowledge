package com.g2rain.knowledge.ontology;

public record OntologyTermSnapshotKey(
    Long organId,
    Long domainId,
    Long bindingGeneration,
    Long ontologyOrganId,
    String ontologyCode,
    Integer ontologyVersionNo,
    String lang
) {
}
