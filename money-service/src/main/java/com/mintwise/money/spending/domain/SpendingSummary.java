package com.mintwise.money.spending.domain;

import java.time.YearMonth;
import java.util.List;

/**
 * Totals for one month. All money in paise, all ratios in basis points. Built by
 * {@link SpendingSummaryCalculator}.
 * @param totalTransfersPaise net TRANSFER categories (Investments and Transfers); never part of spend
 * @param savingsRateBps (income − spend − net Transfers) / income; null when income is zero or less
 * @param previousMonthsWithData 0 to 3: how many previous months the user's history fully
 * covers; the averages are taken over exactly these months
 */
public record SpendingSummary(YearMonth month, long totalIncomePaise, long totalSpendPaise,
		long totalTransfersPaise, Long savingsRateBps, int previousMonthsWithData,
		List<CategorySpend> spendByCategory, List<CategorySpend> transfersByCategory) {

	public SpendingSummary {
		spendByCategory = List.copyOf(spendByCategory);
		transfersByCategory = List.copyOf(transfersByCategory);
	}

}
