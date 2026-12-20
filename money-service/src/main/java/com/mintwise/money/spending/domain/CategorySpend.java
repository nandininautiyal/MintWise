package com.mintwise.money.spending.domain;

/**
 * One category in the monthly summary.
 * @param amountPaise net total this month (refunds already subtracted; may be negative)
 * @param previousAveragePaise average per month over the previous months the user's history
 * fully covers; null when none of the 3 previous months is fully covered
 * @param changeVsAverageBps change of {@code amountPaise} versus that average, in basis points
 * (10,000 = +100%); null when the average is null, zero or negative
 */
public record CategorySpend(String code, String label, long amountPaise, Long previousAveragePaise,
		Long changeVsAverageBps) {
}
