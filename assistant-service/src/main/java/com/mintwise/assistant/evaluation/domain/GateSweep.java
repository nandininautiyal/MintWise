package com.mintwise.assistant.evaluation.domain;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.retrieval.domain.RelevanceGate;

/**
 * Tries every gate threshold from 0.00 to 1.00 and picks one by a rule that was fixed before the first
 * run. Out-of-scope questions don't count: the router will answer those before any search. Pure Java, no Spring.
 */
public final class GateSweep {

	/** The rule, in the order in which it is applied. The report prints it. */
	public static final List<String> RULE = List.of("wrong refusals are at most 5% of the answerable questions",
			"among those, the most correct refusals", "then the fewest wrong refusals", "then the lowest threshold");

	private static final int MAX_WRONG_PERCENT = 5;

	/**
	 * @param correctRefusals unanswerable questions that the gate refuses
	 * @param wrongRefusals answerable questions that the gate refuses
	 */
	public record Row(double threshold, int correctRefusals, int wrongRefusals) {
	}

	private GateSweep() {
		// static helper only
	}

	/** @param useBothLists false: judge by similarity alone, to see what the "top 5 of both" signal does */
	public static List<Row> rows(List<QuestionResult> results, boolean useBothLists) {
		return IntStream.rangeClosed(0, 100)
			.mapToObj(hundredths -> new RelevanceGate(hundredths / 100.0))
			.map(gate -> new Row(gate.threshold(), refusals(results, Kind.UNANSWERABLE, gate, useBothLists),
					refusals(results, Kind.ANSWERABLE, gate, useBothLists)))
			.toList();
	}

	/** Threshold 0 refuses nothing with a similarity of 0 or more, so normally some row is allowed. */
	public static Row pick(List<Row> rows, int answerable) {
		return rows.stream()
			.filter(row -> row.wrongRefusals() <= maxWrongRefusals(answerable))
			.min(Comparator.comparingInt(Row::correctRefusals)
				.reversed()
				.thenComparingInt(Row::wrongRefusals)
				.thenComparingDouble(Row::threshold))
			.orElseThrow(() -> new IllegalStateException("Every threshold refuses too many answerable questions"));
	}

	/** 5%, rounded down: 2 of 41. */
	public static int maxWrongRefusals(int answerable) {
		return answerable * MAX_WRONG_PERCENT / 100;
	}

	public static boolean refuses(QuestionResult result, RelevanceGate gate, boolean useBothLists) {
		return !gate.passes(result.topSimilarity(), useBothLists && result.inTopOfBoth());
	}

	private static int refusals(List<QuestionResult> results, Kind kind, RelevanceGate gate, boolean useBothLists) {
		return (int) results.stream()
			.filter(result -> result.kind() == kind && refuses(result, gate, useBothLists))
			.count();
	}

}
