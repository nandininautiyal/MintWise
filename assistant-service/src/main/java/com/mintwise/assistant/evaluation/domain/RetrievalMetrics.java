package com.mintwise.assistant.evaluation.domain;

import java.util.List;

import com.mintwise.assistant.evaluation.domain.QuestionResult.Placement;

/**
 * How well one way of searching did on a set of answerable questions. Every value is between 0 and 1.
 * Pure Java, no Spring.
 *
 * @param questions how many there were; with 0 the other values say nothing
 * @param recallAt4 share with a right chunk in the top 4
 * @param recallAt8 share with a right chunk in the top 8
 * @param mrr the average of 1 / rank of the first right chunk; 0 for a question without one in the top 8
 * @param recallInPrompt share with a right chunk among those that fit into the prompt
 * @param allFactsInPrompt share where the right chunks in the prompt contain every key fact. Stricter: smaller
 * chunks can separate the facts of one answer, and a right chunk needs only one of them.
 */
public record RetrievalMetrics(int questions, double recallAt4, double recallAt8, double mrr, double recallInPrompt,
		double allFactsInPrompt) {

	/** Fusion keeps 8, so every way of searching is judged on its first 8. */
	public static final int DEPTH = 8;

	public static RetrievalMetrics of(List<Placement> placements) {
		int questions = placements.size();
		if (questions == 0) {
			return new RetrievalMetrics(0, 0, 0, 0, 0, 0);
		}
		double sumOfReciprocals = placements.stream()
			.filter(placement -> placement.isInTop(DEPTH))
			.mapToDouble(placement -> 1.0 / placement.rank())
			.sum();
		return new RetrievalMetrics(questions, share(placements.stream().filter(p -> p.isInTop(4)).count(), questions),
				share(placements.stream().filter(p -> p.isInTop(DEPTH)).count(), questions),
				sumOfReciprocals / questions, share(placements.stream().filter(Placement::inPrompt).count(), questions),
				share(placements.stream().filter(Placement::allFactsInPrompt).count(), questions));
	}

	private static double share(long part, int whole) {
		return (double) part / whole;
	}

}
