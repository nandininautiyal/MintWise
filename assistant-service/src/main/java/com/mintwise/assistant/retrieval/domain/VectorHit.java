package com.mintwise.assistant.retrieval.domain;

/** @param similarity cosine similarity to the question: 1 means the same direction, 0 means unrelated */
public record VectorHit(RetrievedChunk chunk, double similarity) {
}
