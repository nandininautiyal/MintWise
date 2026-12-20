package com.mintwise.money.spending.api;

import java.util.List;

import com.mintwise.money.spending.domain.CategorySpend;
import com.mintwise.money.spending.domain.SpendingSummary;

/**
 * Body of {@code GET /api/v1/spending/summary}. Money in paise, ratios in basis points
 * (100 bps = 1%). Nullable fields are null when the number can't be computed (see each field).
 * @param month {@code YYYY-MM}
 * @param savingsRateBps null when income is zero or less
 * @param previousMonthsWithData 0 to 3: previous months the user's history fully covers
 * (earliest transaction on or before the month's first day); averages are over this many months
 */
public record MonthlySummaryResponse(String month, long totalIncomePaise, long totalSpendPaise,
		long totalTransfersPaise, Long savingsRateBps, int previousMonthsWithData,
		List<CategoryLine> spendByCategory, List<CategoryLine> transfersByCategory) {

	/**
	 * @param previousAveragePaise null when no previous month is fully covered
	 * @param changeVsAverageBps null when the average is null, zero or negative
	 */
	public record CategoryLine(String code, String label, long amountPaise, Long previousAveragePaise,
			Long changeVsAverageBps) {

		static CategoryLine from(CategorySpend spend) {
			return new CategoryLine(spend.code(), spend.label(), spend.amountPaise(), spend.previousAveragePaise(),
					spend.changeVsAverageBps());
		}

	}

	static MonthlySummaryResponse from(SpendingSummary summary) {
		return new MonthlySummaryResponse(summary.month().toString(), summary.totalIncomePaise(),
				summary.totalSpendPaise(), summary.totalTransfersPaise(), summary.savingsRateBps(),
				summary.previousMonthsWithData(),
				summary.spendByCategory().stream().map(CategoryLine::from).toList(),
				summary.transfersByCategory().stream().map(CategoryLine::from).toList());
	}

}
