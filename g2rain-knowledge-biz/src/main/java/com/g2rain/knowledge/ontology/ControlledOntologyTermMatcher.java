package com.g2rain.knowledge.ontology;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 本地最长匹配；不调用 Ontology、不发送正文。 */
public final class ControlledOntologyTermMatcher {

    private static final int MAX_MENTIONS = 5;

    private ControlledOntologyTermMatcher() {
    }

    public static List<String> extract(OntologyTermSnapshot snapshot, String text) {
        if (snapshot == null || snapshot.isEmpty() || text == null || text.isBlank()) {
            return List.of();
        }
        List<String> candidates = new ArrayList<>();
        for (OntologyTerm term : snapshot.terms()) {
            if (term.preferredName() != null && !term.preferredName().isBlank()) {
                candidates.add(term.preferredName().trim());
            }
            if (term.aliases() != null) {
                for (String alias : term.aliases()) {
                    if (alias != null && !alias.isBlank()) {
                        candidates.add(alias.trim());
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingInt(String::length).reversed());
        String haystack = text.toLowerCase(Locale.ROOT);
        Set<String> hits = new LinkedHashSet<>();
        for (String candidate : candidates) {
            if (hits.size() >= MAX_MENTIONS) {
                break;
            }
            String needle = candidate.toLowerCase(Locale.ROOT);
            if (!haystack.contains(needle)) {
                continue;
            }
            boolean coveredByLonger = hits.stream().anyMatch(hit -> hit.toLowerCase(Locale.ROOT).contains(needle));
            if (coveredByLonger) {
                continue;
            }
            hits.add(candidate);
        }
        return List.copyOf(hits);
    }
}
