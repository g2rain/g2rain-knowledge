package com.g2rain.knowledge.client.ontology;

import java.util.List;

/** Ontology 未部署或未启用时的空实现。 */
public class NoOpOntologySemanticClient implements OntologySemanticClient {

    @Override
    public OntologyAvailability checkAvailable(Long ontologyOrganId, String ontologyCode, String lang) {
        return OntologyAvailability.unavailable("ONTOLOGY_DISABLED");
    }

    @Override
    public List<ResolvedMention> resolve(Long ontologyOrganId, String ontologyCode, String lang, List<String> mentions) {
        return List.of();
    }
}
