package com.g2rain.knowledge.client.retrieve;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Equal-weight RRF over ranked candidate lists. */
public final class ReciprocalRankFusion {

    public static final int DEFAULT_K = 60;

    private ReciprocalRankFusion() {
    }

    public static List<RetrievalCandidate> fuse(List<RetrievalCandidate> lexical,
                                                List<RetrievalCandidate> vector,
                                                int limit) {
        return fuse(lexical, vector, limit, DEFAULT_K);
    }

    public static List<RetrievalCandidate> fuse(List<RetrievalCandidate> lexical,
                                                List<RetrievalCandidate> vector,
                                                int limit,
                                                int k) {
        Map<Long, Double> scores = new HashMap<>();
        Map<Long, Integer> bestRank = new HashMap<>();
        accumulate(scores, bestRank, lexical, k);
        accumulate(scores, bestRank, vector, k);
        List<Map.Entry<Long, Double>> ranked = new ArrayList<>(scores.entrySet());
        ranked.sort(Comparator
            .<Map.Entry<Long, Double>>comparingDouble(Map.Entry::getValue).reversed()
            .thenComparingInt(e -> bestRank.getOrDefault(e.getKey(), Integer.MAX_VALUE))
            .thenComparingLong(Map.Entry::getKey));
        return ranked.stream()
            .limit(Math.max(0, limit))
            .map(e -> new RetrievalCandidate(e.getKey(), e.getValue().floatValue()))
            .toList();
    }

    private static void accumulate(Map<Long, Double> scores, Map<Long, Integer> bestRank,
                                   List<RetrievalCandidate> list, int k) {
        if (list == null || list.isEmpty()) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            RetrievalCandidate hit = list.get(i);
            if (hit == null || hit.chunkId() == null) {
                continue;
            }
            int rank = i + 1;
            scores.merge(hit.chunkId(), 1.0d / (k + rank), Double::sum);
            bestRank.merge(hit.chunkId(), rank, Math::min);
        }
    }
}
