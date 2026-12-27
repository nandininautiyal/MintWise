package com.mintwise.assistant.retrieval.domain;

import static com.mintwise.assistant.retrieval.domain.TestChunks.ranked;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RelevanceGateTest {

	@ParameterizedTest(name = "similarity {0}, in top of both {1}: passes {2}")
	@CsvSource({ "0.61, false, true", "0.60, false, true", "0.59, false, false", "0.59, true, true", "0.00, true, true" })
	void passesOnSimilarityOrOnBothLists(double topSimilarity, boolean inTopOfBoth, boolean passes) {
		assertThat(new RelevanceGate(0.60).passes(topSimilarity, inTopOfBoth)).isEqualTo(passes);
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			# case,                   vector,       keyword,      in top of both
			nothing found,            '',           '',           false
			first in both,            a b,          a c,          true
			fifth in both,            a b c d x,    e f g h x,    true
			sixth in one,             a b c d e x,  x,            false
			sixth in the other,       x,            a b c d e x,  false
			no chunk in common,       a b,          c d,          false
			""")
	void looksAtTheTopFiveOfBothLists(String name, String vector, String keyword, boolean expected) {
		assertThat(RelevanceGate.inTopOfBoth(ranked(vector), ranked(keyword))).isEqualTo(expected);
	}

}
