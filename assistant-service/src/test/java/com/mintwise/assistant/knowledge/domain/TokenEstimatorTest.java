package com.mintwise.assistant.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TokenEstimatorTest {

	@ParameterizedTest(name = "\"{0}\" is {1} tokens")
	@CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
			""                    | 0
			"tax"                 | 1
			"standard"            | 1
			"deduction"           | 2
			"tax year"            | 2
			"(a)"                 | 3
			"₹ 75000"             | 6
			"5%"                  | 2
			"responsibilities"    | 3
			""")
	void estimates(String text, int expected) {
		assertThat(TokenEstimator.estimate(text)).isEqualTo(expected);
	}

}
