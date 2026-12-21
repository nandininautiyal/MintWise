package com.mintwise.money.goals.domain;

/**
 * Everything {@link GoalPlanCalculator} needs, already reduced to plain numbers.
 *
 * @param targetPaise the goal amount in today's money
 * @param savedPaise already saved; may be more than the target
 * @param months whole months until the target date, at least 1
 * @param annualReturnBps assumed return a year, in basis points (1200 = 12.00%)
 * @param annualInflationBps assumed inflation a year, in basis points; used only for goals over 12 months
 */
public record GoalPlanInput(long targetPaise, long savedPaise, int months, int annualReturnBps,
		int annualInflationBps) {

	public GoalPlanInput {
		if (targetPaise <= 0) {
			throw new IllegalArgumentException("targetPaise must be positive");
		}
		if (savedPaise < 0) {
			throw new IllegalArgumentException("savedPaise must not be negative");
		}
		if (months < 1) {
			throw new IllegalArgumentException("months must be at least 1");
		}
		if (annualReturnBps < 0 || annualInflationBps < 0) {
			throw new IllegalArgumentException("rates must not be negative");
		}
	}

}
