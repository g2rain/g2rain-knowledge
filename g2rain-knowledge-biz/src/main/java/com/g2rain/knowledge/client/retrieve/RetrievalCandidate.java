package com.g2rain.knowledge.client.retrieve;

/** Index-agnostic retrieval hit before MySQL evidence verification. */
public record RetrievalCandidate(Long chunkId, Float score) {
}
