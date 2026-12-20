package com.mintwise.money.transactions.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Which previous months count towards averages: only those the user's history covers from the
 * first day, i.e. the earliest transaction is on or before that month's 1st.
 */
class CategoryTotalsTest {

	@ParameterizedTest(name = "summary of {0}, history from {1} -> {2} covered months")
	@CsvSource(nullValues = "null", textBlock = """
			# month,  earliest txn, covered
			# no transactions at all
			  2026-11, null,        0
			# Nov's previous months are Aug, Sep, Oct. History from before August: all three.
			  2026-11, 2026-07-31,  3
			# exactly on 1 August still covers August (on or before)
			  2026-11, 2026-08-01,  3
			# one day late: August is partial, so only Sep and Oct
			  2026-11, 2026-08-02,  2
			# the seed-data case: from 22 September, only October
			  2026-11, 2026-09-22,  1
			  2026-11, 2026-10-01,  1
			  2026-11, 2026-10-02,  0
			# history starts in the summary month itself, or later
			  2026-11, 2026-11-01,  0
			  2026-11, 2026-11-15,  0
			# across a year end: Jan 2027's previous months are Oct, Nov, Dec 2026
			  2027-01, 2026-10-01,  3
			  2027-01, 2026-11-15,  1
			""")
	void fullyCoveredPreviousMonths(String month, String earliest, int expected) {
		LocalDate earliestDate = (earliest == null) ? null : LocalDate.parse(earliest);

		assertThat(CategoryTotals.fullyCoveredPreviousMonths(earliestDate, YearMonth.parse(month)))
			.isEqualTo(expected);
	}

}
