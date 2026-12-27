package com.mintwise.assistant.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.mintwise.assistant.evaluation.domain.GateSweep.Row;
import com.mintwise.assistant.evaluation.domain.GoldenEntry.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GateSweepTest {

	/** Rows are written "threshold/correct refusals/wrong refusals"; 41 answerable questions allow 2 wrong ones. */
	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			# case,                                           rows,                          picked
			more than 2 wrong refusals is never allowed,      0.1/1/0 0.2/9/3,               0.1
			most correct refusals before fewest wrong ones,   0.1/4/0 0.2/5/2,               0.2
			then the fewest wrong refusals,                   0.1/5/2 0.2/5/1,               0.2
			then the lowest threshold,                        0.3/5/1 0.1/5/1 0.2/5/1,       0.1
			""")
	void picksByTheRuleInItsOrder(String name, String rows, double picked) {
		List<Row> parsed = Arrays.stream(rows.split(" "))
			.map(row -> row.split("/"))
			.map(r -> new Row(Double.parseDouble(r[0]), Integer.parseInt(r[1]), Integer.parseInt(r[2])))
			.toList();

		assertThat(GateSweep.pick(parsed, 41).threshold()).isEqualTo(picked);
	}

	@Test
	void failsWhenNoThresholdIsAllowed() {
		assertThatThrownBy(() -> GateSweep.pick(List.of(new Row(0.5, 9, 3)), 41))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void countsRefusalsPerThresholdAndIgnoresOutOfScope() {
		List<QuestionResult> results = List.of(result(Kind.ANSWERABLE, 0.70, false),
				result(Kind.UNANSWERABLE, 0.50, false), result(Kind.UNANSWERABLE, 0.55, true),
				result(Kind.OUT_OF_SCOPE, 0.10, false));

		List<Row> gate = GateSweep.rows(results, true);
		List<Row> similarityOnly = GateSweep.rows(results, false);

		assertThat(gate).hasSize(101);
		assertThat(gate.get(50)).isEqualTo(new Row(0.50, 0, 0));
		// The question at 0.55 is in the top 5 of both searches, so the gate never refuses it.
		assertThat(gate.get(60)).isEqualTo(new Row(0.60, 1, 0));
		assertThat(similarityOnly.get(60)).isEqualTo(new Row(0.60, 2, 0));
		assertThat(gate.get(71)).isEqualTo(new Row(0.71, 1, 1));
	}

	private static QuestionResult result(Kind kind, double topSimilarity, boolean inTopOfBoth) {
		return new QuestionResult("id", kind, false, Map.of(), topSimilarity, inTopOfBoth, 1, 1, List.of());
	}

}
