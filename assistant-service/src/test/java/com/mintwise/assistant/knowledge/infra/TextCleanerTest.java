package com.mintwise.assistant.knowledge.infra;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextCleanerTest {

	@ParameterizedTest(name = "\"{0}\" + \"{1}\"")
	@CsvSource(delimiter = '|', textBlock = """
			by notifi-         | cation, specify   | by notification, specify
			certain sub-       | scription         | certain subscription
			under sub-         | section (2)       | under sub-section (2)
			the income-        | tax payable       | the income-tax payable
			a co-              | operative society | a co-operative society
			the Unit-          | Linked Plan       | the Unit-Linked Plan
			Tax Year 2026-     | 27                | Tax Year 2026-27
			the total          | income            | the total income
			up to              | ` 75000           | up to ₹ 75000
			""")
	void joinsPrintedLines(String first, String second, String expected) {
		StringBuilder text = new StringBuilder();
		TextCleaner.join(text, first);
		TextCleaner.join(text, second);

		assertThat(text).hasToString(expected);
	}

}
