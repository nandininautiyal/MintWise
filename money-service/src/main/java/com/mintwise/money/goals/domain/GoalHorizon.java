package com.mintwise.money.goals.domain;

import java.util.List;

/**
 * How far away a goal is, and the product categories commonly used for that horizon
 * (docs/hld.md, Section 6). Education, not advice: categories only, never named funds, schemes or
 * stocks (SEBI education-vs-advice boundary).
 * <p>
 * The HLD's "1 to 3 years" and the gap from 3 to 5 years are merged into the more conservative
 * {@link #ONE_TO_FIVE_YEARS} group.
 */
public enum GoalHorizon {

	UNDER_ONE_YEAR("Under 1 year", List.of("Savings account", "Fixed deposit (FD)", "Liquid fund")),

	ONE_TO_FIVE_YEARS("1 to 5 years",
			List.of("Fixed deposit (FD)", "Recurring deposit (RD)", "Short-duration debt fund")),

	FIVE_YEARS_PLUS("5 years or more",
			List.of("Diversified equity index fund", "PPF or NPS (for retirement goals)"));

	private final String label;

	private final List<String> productCategories;

	GoalHorizon(String label, List<String> productCategories) {
		this.label = label;
		this.productCategories = productCategories;
	}

	/** Under 12 months, 12 to 59 months, 60 months or more. */
	public static GoalHorizon forMonths(int months) {
		if (months < 12) {
			return UNDER_ONE_YEAR;
		}
		if (months < 60) {
			return ONE_TO_FIVE_YEARS;
		}
		return FIVE_YEARS_PLUS;
	}

	public String label() {
		return label;
	}

	public List<String> productCategories() {
		return productCategories;
	}

}
