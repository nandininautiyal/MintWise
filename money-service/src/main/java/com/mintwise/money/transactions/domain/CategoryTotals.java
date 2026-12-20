package com.mintwise.money.transactions.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Per-category totals for a month and the previous months the user's history fully covers.
 * @param categories one entry per category with at least one transaction in the month or in the
 * covered previous months
 * @param previousMonthsWithData how many of the 3 previous months (0 to 3) the user's history
 * fully covers (see {@link #fullyCoveredPreviousMonths}); each category's previous total is summed
 * over exactly these months, and the spending summary divides by this number
 */
public record CategoryTotals(List<CategoryTotal> categories, int previousMonthsWithData) {

	public CategoryTotals {
		categories = List.copyOf(categories);
	}

	/**
	 * How many of the 3 months before {@code month} the user's history covers completely.
	 * <p>
	 * A previous month counts only if the user's earliest transaction is on or before its first
	 * day. A month the history starts in the middle of is left out: with statements starting on
	 * 22 September, September holds a week of data, and averaging it with full months would make
	 * a steady ₹22,000 rent look like ₹11,000.
	 * <p>
	 * The covered months are always the most recent ones (if September is covered, so are October
	 * and November), so they form one unbroken range ending just before {@code month}.
	 * @param earliestTransaction the user's first transaction date ever, or null if there is none
	 */
	public static int fullyCoveredPreviousMonths(LocalDate earliestTransaction, YearMonth month) {
		if (earliestTransaction == null) {
			return 0;
		}
		int covered = 0;
		for (int monthsBack = 1; monthsBack <= 3; monthsBack++) {
			LocalDate firstDay = month.minusMonths(monthsBack).atDay(1);
			if (!earliestTransaction.isAfter(firstDay)) {
				covered++;
			}
		}
		return covered;
	}

}
