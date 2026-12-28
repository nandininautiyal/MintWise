package com.mintwise.assistant.evaluation.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import com.mintwise.assistant.evaluation.domain.GateSweep.Row;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import com.mintwise.assistant.retrieval.domain.RelevanceGate;

/**
 * Turns the results of one evaluation run into numbers (for eval_runs) and into Markdown (to read). Pure
 * Java, no Spring.
 *
 * @param configuredGate the gate the app uses now; the sweep may pick another threshold
 */
public record RetrievalReport(List<QuestionResult> results, RelevanceGate configuredGate) {

	public Map<String, Object> metrics() {
		Map<String, Object> metrics = new LinkedHashMap<>();
		metrics.put("all", metricsPerMode(result -> true));
		metrics.put("verifiedOnly", metricsPerMode(QuestionResult::verified));
		metrics.put("gate", gateMetrics(true));
		metrics.put("gateBySimilarityOnly", gateMetrics(false));
		metrics.put("medianMs", median(results.stream().map(QuestionResult::totalMs).toList()));
		metrics.put("slowestMs", slowest(results.stream().map(QuestionResult::totalMs).toList()));
		return metrics;
	}

	public String toMarkdown(UUID runId, String commit, Map<String, Object> config) {
		StringBuilder page = new StringBuilder("# Retrieval evaluation\n\n");
		page.append("Run `%s`, commit `%s`.\n\n".formatted(runId, commit));
		config.forEach((name, value) -> page.append("- %s: `%s`\n".formatted(name, value)));
		page.append("\nQuestions: %d answerable, %d unanswerable, %d out of scope. Verified by a person: %d of %d.\n"
			.formatted(count(Kind.ANSWERABLE), count(Kind.UNANSWERABLE), count(Kind.OUT_OF_SCOPE),
					results.stream().filter(QuestionResult::verified).count(), results.size()));
		appendMetrics(page, "All answerable questions", metricsPerMode(result -> true));
		appendMetrics(page, "Verified answerable questions only", metricsPerMode(QuestionResult::verified));
		appendGate(page);
		appendTimes(page);
		appendQuestions(page);
		return page.toString();
	}

	private Map<SearchMode, RetrievalMetrics> metricsPerMode(Predicate<QuestionResult> which) {
		Map<SearchMode, RetrievalMetrics> metrics = new LinkedHashMap<>();
		for (SearchMode mode : SearchMode.values()) {
			metrics.put(mode, RetrievalMetrics.of(of(Kind.ANSWERABLE).stream()
				.filter(which)
				.map(result -> result.placements().get(mode))
				.toList()));
		}
		return metrics;
	}

	private Map<String, Object> gateMetrics(boolean useBothLists) {
		List<Row> rows = GateSweep.rows(results, useBothLists);
		return Map.of("rows", rows, "picked", GateSweep.pick(rows, count(Kind.ANSWERABLE)));
	}

	private static void appendMetrics(StringBuilder page, String title, Map<SearchMode, RetrievalMetrics> metrics) {
		int questions = metrics.get(SearchMode.VECTOR).questions();
		page.append("\n## %s (%d)\n\n".formatted(title, questions));
		if (questions == 0) {
			page.append("None, so there is nothing to report.\n");
			return;
		}
		page.append("| Search | Recall@4 | Recall@8 | MRR | Recall in the prompt | "
				+ "All key facts in the prompt |\n|---|---|---|---|---|---|\n");
		metrics.forEach((mode, m) -> page.append("| %s | %s | %s | %s | %s | %s |\n".formatted(mode.label(),
				percent(m.recallAt4()), percent(m.recallAt8()), decimals(m.mrr(), 2), percent(m.recallInPrompt()),
				percent(m.allFactsInPrompt()))));
	}

	private void appendGate(StringBuilder page) {
		int answerable = count(Kind.ANSWERABLE);
		int unanswerable = count(Kind.UNANSWERABLE);
		List<Row> rows = GateSweep.rows(results, true);
		List<Row> similarityOnly = GateSweep.rows(results, false);
		page.append("\n## Relevance gate\n\nThe threshold is picked by this rule, fixed before the first run:\n\n");
		for (int i = 0; i < GateSweep.RULE.size(); i++) {
			page.append("%d. %s%s\n".formatted(i + 1, GateSweep.RULE.get(i),
					(i == 0) ? " (%d of %d)".formatted(GateSweep.maxWrongRefusals(answerable), answerable) : ""));
		}
		page.append("\n\"Gate\" passes on similarity or a chunk in the top %d of both searches. \"Similarity only\" "
			.formatted(RelevanceGate.TOP));
		page.append("leaves the second signal out, for comparison. Rows where nothing changes are left out.\n\n");
		page.append("| Threshold | Gate: correct refusals (of %d) | Gate: wrong refusals (of %d) | "
			.formatted(unanswerable, answerable));
		page.append("Similarity only: correct | Similarity only: wrong |\n|---|---|---|---|---|\n");
		for (int i = 0; i < rows.size(); i++) {
			if (i == 0 || !sameCounts(rows.get(i), rows.get(i - 1))
					|| !sameCounts(similarityOnly.get(i), similarityOnly.get(i - 1))) {
				page.append("| %s | %d | %d | %d | %d |\n".formatted(decimals(rows.get(i).threshold(), 2),
						rows.get(i).correctRefusals(), rows.get(i).wrongRefusals(),
						similarityOnly.get(i).correctRefusals(), similarityOnly.get(i).wrongRefusals()));
			}
		}
		page.append("\n- Picked by the rule: **%s**\n".formatted(describe(GateSweep.pick(rows, answerable))));
		page.append("- The rule on similarity only would pick: %s\n"
			.formatted(describe(GateSweep.pick(similarityOnly, answerable))));
		page.append("- Set in the app now: %s\n".formatted(decimals(configuredGate.threshold(), 2)));
		page.append("- Out-of-scope questions the app's gate refuses (not part of the rule): %d of %d\n"
			.formatted(of(Kind.OUT_OF_SCOPE).stream()
				.filter(result -> GateSweep.refuses(result, configuredGate, true))
				.count(), count(Kind.OUT_OF_SCOPE)));
	}

	private void appendTimes(StringBuilder page) {
		page.append("\n## Time per question\n\n| Step | Median ms | Slowest ms |\n|---|---|---|\n");
		appendTime(page, "Embed the question", results.stream().map(QuestionResult::embedMs).toList());
		appendTime(page, "Both searches and fusion", results.stream().map(QuestionResult::searchMs).toList());
		appendTime(page, "Total", results.stream().map(QuestionResult::totalMs).toList());
	}

	private static void appendTime(StringBuilder page, String step, List<Double> times) {
		page.append("| %s | %s | %s |\n".formatted(step, decimals(median(times), 1), decimals(slowest(times), 1)));
	}

	private void appendQuestions(StringBuilder page) {
		page.append("\n## Every question\n\nRank of the first right chunk (- if not in the top %d).\n\n"
			.formatted(RetrievalMetrics.DEPTH));
		page.append("| Question | Kind | Vector | Keyword | Hybrid | In prompt | Top similarity | Top 5 of both | "
				+ "First three found |\n|---|---|---|---|---|---|---|---|---|\n");
		for (QuestionResult result : results) {
			boolean answerable = result.kind() == Kind.ANSWERABLE;
			List<String> cells = new ArrayList<>(List.of(result.id(), result.kind().name()));
			for (SearchMode mode : List.of(SearchMode.VECTOR, SearchMode.KEYWORD_ANY_WORD, SearchMode.HYBRID_ANY_WORD)) {
				Integer rank = answerable ? result.placements().get(mode).rank() : null;
				cells.add((rank != null) ? rank.toString() : answerable ? "-" : "");
			}
			cells.add(answerable ? yesNo(result.placements().get(SearchMode.HYBRID_ANY_WORD).inPrompt()) : "");
			cells.add(decimals(result.topSimilarity(), 3));
			cells.add(yesNo(result.inTopOfBoth()));
			cells.add(String.join("; ", result.found().stream().limit(3).toList()));
			page.append("| ").append(String.join(" | ", cells)).append(" |\n");
		}
	}

	private static String describe(Row row) {
		return "%s (%d correct refusals, %d wrong refusals)".formatted(decimals(row.threshold(), 2),
				row.correctRefusals(), row.wrongRefusals());
	}

	private static boolean sameCounts(Row one, Row other) {
		return one.correctRefusals() == other.correctRefusals() && one.wrongRefusals() == other.wrongRefusals();
	}

	private List<QuestionResult> of(Kind kind) {
		return results.stream().filter(result -> result.kind() == kind).toList();
	}

	private int count(Kind kind) {
		return of(kind).size();
	}

	/** With an even number of values, the average of the two in the middle. */
	static double median(List<Double> values) {
		if (values.isEmpty()) {
			return 0;
		}
		List<Double> sorted = values.stream().sorted().toList();
		int middle = sorted.size() / 2;
		return (sorted.size() % 2 == 1) ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
	}

	private static double slowest(List<Double> values) {
		return values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
	}

	private static String percent(double share) {
		return decimals(share * 100, 1) + "%";
	}

	/** Locale.ROOT: always a point, never a comma, whatever the laptop's language. */
	private static String decimals(double value, int decimals) {
		return String.format(Locale.ROOT, "%." + decimals + "f", value);
	}

	private static String yesNo(boolean value) {
		return value ? "yes" : "no";
	}

}
