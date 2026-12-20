package com.g2rain.knowledge.client.retrieve;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReciprocalRankFusionTest {

    @Test
    void fusePrefersItemsRankedInBothChannels() {
        List<RetrievalCandidate> lexical = List.of(
            new RetrievalCandidate(2L, 10f),
            new RetrievalCandidate(1L, 9f),
            new RetrievalCandidate(3L, 8f)
        );
        List<RetrievalCandidate> vector = List.of(
            new RetrievalCandidate(2L, 0.9f),
            new RetrievalCandidate(4L, 0.8f),
            new RetrievalCandidate(1L, 0.7f)
        );

        List<RetrievalCandidate> fused = ReciprocalRankFusion.fuse(lexical, vector, 3);

        assertEquals(3, fused.size());
        assertEquals(2L, fused.getFirst().chunkId());
        assertEquals(1L, fused.get(1).chunkId());
    }
}
