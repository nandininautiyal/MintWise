package com.mintwise.assistant.retrieval.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class KeywordQuestionTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			How much cess?                 | How or much or cess
			PPF or LIC                     | PPF or LIC
			-tax "old regime"              | tax or old or regime
			about 11.5 lakh in 2026-27.    | about or 11.5 or lakh or in or 2026 or 27
			87A rebate                     | 87A or rebate
			?!                             | ''
			""")
	void putsOrBetweenTheWords(String question, String expected) {
		assertThat(KeywordQuestion.anyWord(question)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			Under section 202, when?          | Section 202
			What does Section 202(1) say?     | Section 202
			section 80c limit                 | Section 80C
			sec. 19 and u/s 156               | Section 19;Section 156
			section 263 ke hisaab se          | Section 263
			section 19, then section 19 again | Section 19
			I earn 202 a day                  | ''
			which section is it?              | ''
			""")
	void findsNamedSections(String question, String expected) {
		assertThat(String.join(";", KeywordQuestion.namedSections(question))).isEqualTo(expected);
	}

}
