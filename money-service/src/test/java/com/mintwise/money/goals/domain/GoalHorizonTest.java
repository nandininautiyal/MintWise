package com.mintwise.money.goals.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GoalHorizonTest {

	@ParameterizedTest(name = "{0} months -> {1}")
	@CsvSource(textBlock = """
			1,   UNDER_ONE_YEAR
			11,  UNDER_ONE_YEAR
			12,  ONE_TO_FIVE_YEARS
			36,  ONE_TO_FIVE_YEARS
			37,  ONE_TO_FIVE_YEARS
			59,  ONE_TO_FIVE_YEARS
			60,  FIVE_YEARS_PLUS
			600, FIVE_YEARS_PLUS
			""")
	void boundaries(int months, GoalHorizon expected) {
		assertThat(GoalHorizon.forMonths(months)).isEqualTo(expected);
	}

}
