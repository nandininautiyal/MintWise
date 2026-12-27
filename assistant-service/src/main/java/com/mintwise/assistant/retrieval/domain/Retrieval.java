package com.mintwise.assistant.retrieval.domain;

import java.time.Duration;
import java.util.List;

/**
 * Everything one search found. Answering needs {@code relevant} and {@code fused}; the evaluation also
 * looks at the two separate lists and the times.
 *
 * @param vector by similarity, highest first
 * @param keyword by keyword rank, after the chunks of a section that the question names
 * @param fused the best chunks of both lists together
 * @param inTopOfBoth a chunk is near the top of both lists (see {@link RelevanceGate})
 * @param relevant the relevance gate's decision
 * @param embedTime for turning the question into a vector
 * @param searchTime for both searches and the fusion
 */
public record Retrieval(List<VectorHit> vector, List<RetrievedChunk> keyword, List<RetrievedChunk> fused,
		boolean inTopOfBoth, boolean relevant, Duration embedTime, Duration searchTime) {

	public List<RetrievedChunk> vectorChunks() {
		return vector.stream().map(VectorHit::chunk).toList();
	}

	/** 0 if the vector search found nothing, which happens only when no chunk passes the filters. */
	public double topSimilarity() {
		return vector.isEmpty() ? 0 : vector.getFirst().similarity();
	}

}
