package com.mintwise.money.spending.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

import com.mintwise.money.transactions.domain.CategoryKind;
import com.mintwise.money.transactions.domain.CategoryTotal;
import com.mintwise.money.transactions.domain.CategoryTotals;

/**
 * Turns the database's per-category totals into the monthly summary. Pure arithmetic, no Spring
 * and no database, so every rule can be unit-tested with plain numbers.
 * <p>
 * <b>Rounding rule:</b> every division rounds to the nearest whole paisa or basis point, and an
 * exact half goes away from zero ({@link RoundingMode#HALF_UP}): 2.5 → 3, −2.5 → −3.
 */
public final class SpendingSummaryCalculator {

	/** The only TRANSFER category that counts as saved; other transfers reduce savings. */
	static final String INVESTMENTS = "INVESTMENTS";

	private static final BigDecimal BPS_PER_WHOLE = BigDecimal.valueOf(10_000);

	/** Largest amount first; equal amounts by code, so the order is always the same. */
	private static final Comparator<CategorySpend> LARGEST_FIRST =
			Comparator.comparingLong(CategorySpend::amountPaise).reversed().thenComparing(CategorySpend::code);

	private SpendingSummaryCalculator() {
	}

	public static SpendingSummary calculate(YearMonth month, CategoryTotals totals) {
		int previousMonths = totals.previousMonthsWithData();
		List<CategoryTotal> rows = totals.categories();

		long income = sumOfMonth(rows, CategoryKind.INCOME);
		long spend = sumOfMonth(rows, CategoryKind.SPEND);
		long transfers = sumOfMonth(rows, CategoryKind.TRANSFER);
		// Money sent to people is gone from your pocket; money put into investments is saved.
		long netTransfersExceptInvestments = rows.stream()
			.filter(row -> row.kind() == CategoryKind.TRANSFER && !row.code().equals(INVESTMENTS))
			.mapToLong(CategoryTotal::monthPaise)
			.sum();

		return new SpendingSummary(month, income, spend, transfers,
				savingsRateBps(income, spend, netTransfersExceptInvestments), previousMonths,
				categoriesOf(rows, CategoryKind.SPEND, previousMonths),
				categoriesOf(rows, CategoryKind.TRANSFER, previousMonths));
	}

	/**
	 * (income − spend − net transfers other than investments) / income, in basis points.
	 * Null when income is zero or negative: there is nothing meaningful to divide by.
	 * Negative when more went out than came in.
	 */
	static Long savingsRateBps(long income, long spend, long netTransfersExceptInvestments) {
		if (income <= 0) {
			return null;
		}
		return ratioBps(income - spend - netTransfersExceptInvestments, income);
	}

	/**
	 * Average per month over the fully covered previous months, rounded to a whole paisa. Null
	 * when no previous month is fully covered.
	 */
	static Long previousAveragePaise(long previousPaise, int previousMonths) {
		if (previousMonths == 0) {
			return null;
		}
		return divideRounded(BigDecimal.valueOf(previousPaise), BigDecimal.valueOf(previousMonths));
	}

	/**
	 * (month − average) / average, in basis points. Null when there is no average, or it is zero
	 * or negative (a percentage change from nothing, or from a net refund, means nothing).
	 * <p>
	 * Computed from the exact sum rather than the rounded average, so we never round twice:
	 * with average = previous / n, (month − average) / average = (n × month − previous) / previous.
	 */
	static Long changeVsAverageBps(long monthPaise, long previousPaise, int previousMonths) {
		if (previousMonths == 0 || previousPaise <= 0) {
			return null;
		}
		return ratioBps(Math.subtractExact(Math.multiplyExact(previousMonths, monthPaise), previousPaise),
				previousPaise);
	}

	private static long sumOfMonth(List<CategoryTotal> rows, CategoryKind kind) {
		return rows.stream().filter(row -> row.kind() == kind).mapToLong(CategoryTotal::monthPaise).sum();
	}

	private static List<CategorySpend> categoriesOf(List<CategoryTotal> rows, CategoryKind kind,
			int previousMonths) {
		return rows.stream()
			.filter(row -> row.kind() == kind)
			.map(row -> new CategorySpend(row.code(), row.label(), row.monthPaise(),
					previousAveragePaise(row.previousPaise(), previousMonths),
					changeVsAverageBps(row.monthPaise(), row.previousPaise(), previousMonths)))
			.sorted(LARGEST_FIRST)
			.toList();
	}

	/** part / whole as basis points. BigDecimal, so part × 10,000 can never overflow a long. */
	private static long ratioBps(long part, long whole) {
		return divideRounded(BigDecimal.valueOf(part).multiply(BPS_PER_WHOLE), BigDecimal.valueOf(whole));
	}

	private static long divideRounded(BigDecimal numerator, BigDecimal denominator) {
		return numerator.divide(denominator, 0, RoundingMode.HALF_UP).longValueExact();
	}

}
