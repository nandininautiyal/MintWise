package com.mintwise.assistant.evaluation.domain;

import java.util.List;
import java.util.Map;

import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;

/**
 * What search did with one golden question.
 *
 * @param placements where the first right chunk was, per way of searching; empty unless ANSWERABLE
 * @param topSimilarity the similarity of the best chunk of the vector search
 * @param inTopOfBoth a chunk was in the top 5 of both searches
 * @param found the chunks the app would use, best first, as "ITA2025-S202: Section 202(1)"
 */
public record QuestionResult(String id, Kind kind, boolean verified, Map<SearchMode, Placement> placements,
		double topSimilarity, boolean inTopOfBoth, double embedMs, double searchMs, List<String> found) {

	/**
	 * @param rank of the first right chunk, from 1; null if it isn't in the top {@link RetrievalMetrics#DEPTH}
	 * @param inPrompt a right chunk is among those that fit into the prompt
	 * @param allFactsInPrompt the right chunks in the prompt contain every key fact together
	 * @param promptChunks how many chunks fit into the prompt
	 */
	public record Placement(Integer rank, boolean inPrompt, boolean allFactsInPrompt, int promptChunks) {

		boolean isInTop(int count) {
			return rank != null && rank <= count;
		}

	}

	public double totalMs() {
		return embedMs + searchMs;
	}

}
