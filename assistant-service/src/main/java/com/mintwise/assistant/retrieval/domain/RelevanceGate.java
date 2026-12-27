package com.mintwise.assistant.retrieval.domain;

import java.util.List;
import java.util.UUID;

/**
 * Decides whether the search results are good enough to answer from. If not, the language model isn't
 * called and the user is told that the sources don't cover the question. Pure Java, no Spring.
 *
 * @param threshold the lowest top similarity that passes; picked from the evaluation set
 */
public record RelevanceGate(double threshold) {

	/** A chunk this high in both lists passes, whatever its similarity. */
	public static final int TOP = 5;

	public boolean passes(double topSimilarity, boolean inTopOfBoth) {
		return topSimilarity >= threshold || inTopOfBoth;
	}

	/** Is one chunk among the first {@value #TOP} of both lists? */
	public static boolean inTopOfBoth(List<RetrievedChunk> vector, List<RetrievedChunk> keyword) {
		List<UUID> topByKeyword = keyword.stream().limit(TOP).map(RetrievedChunk::id).toList();
		return vector.stream().limit(TOP).map(RetrievedChunk::id).anyMatch(topByKeyword::contains);
	}

}
