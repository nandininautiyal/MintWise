package com.mintwise.assistant.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import com.mintwise.assistant.evaluation.domain.QuestionResult.Placement;
import org.junit.jupiter.api.Test;

class RetrievalMetricsTest {

	@Test
	void workedExample() {
		// First right chunk at rank 1, 4, 5 and nowhere; the first two fit into the prompt, and only
		// the first of them with all key facts.
		RetrievalMetrics metrics = RetrievalMetrics.of(List.of(new Placement(1, true, true, 2),
				new Placement(4, true, false, 2),
				new Placement(5, false, false, 3), new Placement(null, false, false, 2)));

		assertThat(metrics.questions()).isEqualTo(4);
		assertThat(metrics.recallAt4()).isEqualTo(0.5);
		assertThat(metrics.recallAt8()).isEqualTo(0.75);
		assertThat(metrics.mrr()).isCloseTo((1 + 0.25 + 0.2) / 4, within(1e-9));
		assertThat(metrics.recallInPrompt()).isEqualTo(0.5);
		assertThat(metrics.allFactsInPrompt()).isEqualTo(0.25);
	}

	@Test
	void noQuestionsGiveZerosNotAnError() {
		assertThat(RetrievalMetrics.of(List.of())).isEqualTo(new RetrievalMetrics(0, 0, 0, 0, 0, 0));
	}

}
