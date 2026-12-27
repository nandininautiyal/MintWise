package com.mintwise.assistant.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SectionUnitsTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			Section 202(1)                              | 1               | true
			Section 202(1)                              | 2               | false
			Section 22(2) to (6)                        | 4               | true
			Section 22(2) to (6)                        | 1               | false
			Section 126(8) to (10)                      | 9               | true
			Rule 279(1) to (2)                          | 1               | true
			Schedule III, Sl. No. 8, Sl. No. 10         | 10              | true
			Schedule III, Sl. No. 8, Sl. No. 10         | 9               | false
			Schedule XV, paragraph 1                    | 1               | true
			First Schedule, Part I-B, Paragraph A(II)   | Paragraph A(II) | true
			First Schedule, Part I-B, Paragraph A(II)   | Paragraph A(I)  | false
			Transition FAQs, Q1.2, Q1.7                 | Q1.7            | true
			Transition FAQs, Q1.2, Q1.7                 | Q1.5            | false
			FAQs on Computation of Tax, Q12 to Q13      | Q12             | true
			Transition FAQs, Q8.10 to Q8.11             | Q8.11           | true
			Transition FAQs, Q8.10 to Q8.11             | Q8.1            | false
			Section 123                                 | 123             | false
			""")
	void covers(String sectionRef, String unit, boolean covered) {
		assertThat(SectionUnits.covers(sectionRef, unit)).isEqualTo(covered);
	}

}
