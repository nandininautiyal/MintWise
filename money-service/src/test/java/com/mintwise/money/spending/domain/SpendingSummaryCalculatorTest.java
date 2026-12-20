package com.mintwise.money.spending.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;

import com.mintwise.money.transactions.domain.CategoryKind;
import com.mintwise.money.transactions.domain.CategoryTotal;
import com.mintwise.money.transactions.domain.CategoryTotals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Table-driven tests of the summary arithmetic. All amounts in paise; "null" means the value
 * can't be computed. Rounding rule: nearest whole unit, an exact half away from zero.
 */
class SpendingSummaryCalculatorTest {

	@ParameterizedTest(name = "income {0}, spend {1}, transfers {2} -> {3} bps")
	@CsvSource(nullValues = "null", textBlock = """
			# income,   spend,     net transfers, expected bps
			# (8,000,000 - 2,700,000 - 200,000) / 8,000,000 = 0.6375
			  8000000,  2700000,   200000,        6375
			# nothing spent: everything saved
			  5000000,  0,         0,             10000
			# overspent by 10% of income
			  100000,   110000,    0,             -1000
			# a friend paid back more than was sent: net transfers -10,000 add to savings
			  100000,   50000,     -10000,        6000
			# 2/3 = 6666.67 -> 6667;  1/3 = 3333.33 -> 3333
			  3,        1,         0,             6667
			  3,        2,         0,             3333
			# 19,999 / 20,000 = 9999.5 bps -> 10000 (half away from zero)
			  20000,    1,         0,             10000
			# -1 / 20,000 = -0.5 bps -> -1 (half away from zero)
			  20000,    20001,     0,             -1
			# no income, or only a salary reversal: nothing to divide by
			  0,        100000,    0,             null
			  -500,     0,         0,             null
			""")
	void savingsRate(long income, long spend, long netTransfers, Long expectedBps) {
		assertThat(SpendingSummaryCalculator.savingsRateBps(income, spend, netTransfers)).isEqualTo(expectedBps);
	}

	@ParameterizedTest(name = "month {0}, previous {1} over {2} months -> avg {3}, change {4} bps")
	@CsvSource(nullValues = "null", textBlock = """
			# month,  previous sum, months with data, average, change bps
			# avg 900,000 / 3 = 300,000; (400,000 - 300,000) / 300,000 = 0.3333 -> 3333
			  400000, 900000,       3,                300000,  3333
			# avg 100,000 / 3 = 33,333.33 -> 33,333; change (3 x 300,000 - 100,000) / 100,000 = 8 -> 80000
			  300000, 100000,       3,                33333,   80000
			# nothing this month: -100%
			  0,      150000,       3,                50000,   -10000
			# only 1 previous month had data: avg = that month; (300,000 - 200,000) / 200,000 = 0.5
			  300000, 200000,       1,                200000,  5000
			# 2 months: avg 3 / 2 = 1.5 -> 2 (half up); change uses the exact 1.5: (0 - 1.5) / 1.5 = -1
			  0,      3,            2,                2,       -10000
			# avg 1,000 / 3 = 333.33 -> 333; change (3 x 100 - 1,000) / 1,000 = -0.7 -> -7000
			  100,    1000,         3,                333,     -7000
			# previous months had data, but none in this category: avg 0, change undefined
			  500,    0,            2,                0,       null
			# previous months net negative (refunds): avg shown, change undefined
			  100,    -300,         3,                -100,    null
			# no previous month had any data
			  500,    0,            0,                null,    null
			""")
	void averageAndChange(long month, long previous, int previousMonths, Long expectedAverage, Long expectedChange) {
		assertThat(SpendingSummaryCalculator.previousAveragePaise(previous, previousMonths)).isEqualTo(expectedAverage);
		assertThat(SpendingSummaryCalculator.changeVsAverageBps(month, previous, previousMonths))
			.isEqualTo(expectedChange);
	}

	@Test
	void splitsByKindSumsTotalsAndSortsLargestFirst() {
		CategoryTotals totals = new CategoryTotals(List.of(
				new CategoryTotal("DINING_OUT", "Dining out", CategoryKind.SPEND, 300, 0),
				new CategoryTotal("INVESTMENTS", "Investments", CategoryKind.TRANSFER, 1000, 0),
				new CategoryTotal("RENT", "Rent", CategoryKind.SPEND, 5000, 0),
				new CategoryTotal("SALARY", "Salary", CategoryKind.INCOME, 10000, 0),
				new CategoryTotal("SHOPPING", "Shopping", CategoryKind.SPEND, -200, 0), // net refund
				new CategoryTotal("GROCERIES", "Groceries", CategoryKind.SPEND, 300, 0),
				new CategoryTotal("TRANSFERS", "Transfers", CategoryKind.TRANSFER, 500, 0)), 1);

		SpendingSummary summary = SpendingSummaryCalculator.calculate(YearMonth.of(2026, 11), totals);

		assertThat(summary.totalIncomePaise()).isEqualTo(10000);
		assertThat(summary.totalSpendPaise()).isEqualTo(5000 + 300 + 300 - 200); // 5,400
		assertThat(summary.totalTransfersPaise()).isEqualTo(1000 + 500);
		// (10,000 - 5,400 - 500) / 10,000 = 0.41: only Transfers reduce savings, not Investments
		assertThat(summary.savingsRateBps()).isEqualTo(4100);
		assertThat(summary.spendByCategory()).extracting(CategorySpend::code)
			.containsExactly("RENT", "DINING_OUT", "GROCERIES", "SHOPPING"); // 300 = 300: by code
		assertThat(summary.transfersByCategory()).extracting(CategorySpend::code)
			.containsExactly("INVESTMENTS", "TRANSFERS");
	}

}
