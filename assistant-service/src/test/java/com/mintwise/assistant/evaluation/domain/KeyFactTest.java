package com.mintwise.assistant.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class KeyFactTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			the initial tax year and seven tax years after it | true
			for seven years                                   | false
			for 8 years in all                                | true
			for eight years in all                            | true
			for 6 years                                       | false
			for 18 years                                      | false
			""")
	void anyOneWordingIsEnough(String text, boolean found) {
		assertThat(new KeyFact(List.of("initial tax year and seven tax years", "8 years")).isIn(text)).isEqualTo(found);
	}

	@Test
	void needsAWordingAndNoneMayBeBlank() {
		assertThatIllegalArgumentException().isThrownBy(() -> new KeyFact(List.of()));
		assertThatIllegalArgumentException().isThrownBy(() -> new KeyFact(List.of("4%", " ")));
	}

}
