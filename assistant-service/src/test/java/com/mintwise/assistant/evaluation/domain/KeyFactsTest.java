package com.mintwise.assistant.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class KeyFactsTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			₹ 75000                    | 75000
			₹1,000                     | 1000
			Rs. 12,00,000              | 1200000
			Rs 1.5 lakh                | 150000
			twelve lakh rupees         | 1200000 rupees
			forty-five lakh            | 4500000
			2 crores                   | 20000000
			15 per cent                | 15%
			4 %                        | 4%
			Section   123              | section 123
			offers 5 things            | offers 5 things
			fifty per cent             | 50%
			Forty five lakh            | 4500000
			five crore                 | 50000000
			nine months                | 9 months
			twenty-one days            | 21 days
			ninety nine                | 99
			five ten                   | 5 10
			someone often weighs       | someone often weighs
			""")
	void normalises(String text, String expected) {
		assertThat(KeyFacts.normalise(text)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "zero, 0", "one, 1", "two, 2", "three, 3", "four, 4", "five, 5", "six, 6", "seven, 7", "eight, 8",
			"nine, 9", "ten, 10", "eleven, 11", "twelve, 12", "thirteen, 13", "fourteen, 14", "fifteen, 15",
			"sixteen, 16", "seventeen, 17", "eighteen, 18", "nineteen, 19", "twenty, 20" })
	void aNumberWordAndItsDigitsAreTheSame(String word, String digits) {
		assertThat(KeyFacts.contains("within " + digits + " months", word + " months")).isTrue();
		assertThat(KeyFacts.contains("within " + word + " months", digits + " months")).isTrue();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			up to twelve lakh rupees, 100%      | ₹ 1200000  | true
			You pay nothing up to ₹12 lakh.     | ₹ 1200000  | true
			does not exceed ₹ 500000.           | ₹ 500000   | true
			at the rate of 4% of such tax       | 4%         | true
			Form No. 130 under the new Act      | 130        | true
			at the rate of 25%                  | 5%         | false
			at the rate of 0.5%                 | 5%         | false
			not exceed ₹ 150000                 | ₹ 50000    | false
			not exceed ₹ 500000                 | ₹ 50000    | false
			about 12.5 lakh                     | ₹ 1200000  | false
			section 1302                        | 130        | false
			within nineteen months              | 9 months   | false
			within twenty-nine months           | nine months | false
			for sixty years                     | six years  | false
			""")
	void findsOnlyWholeFacts(String text, String fact, boolean found) {
		assertThat(KeyFacts.contains(text, fact)).isEqualTo(found);
	}

}
