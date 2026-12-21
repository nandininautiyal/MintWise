package com.mintwise.money.goals.domain;

import java.util.List;

/**
 * The result of {@link GoalPlanCalculator}.
 *
 * @param monthlyPaise amount to put aside at the end of each month, a whole number of rupees; 0 if on track
 * @param inflationAdjustedTargetPaise the target in money of the target date (equal to the target
 * for goals 12 months away or less)
 * @param months the months the plan covers
 * @param assumptions the assumptions behind the numbers, in plain words, to show to the user
 */
public record GoalPlan(long monthlyPaise, long inflationAdjustedTargetPaise, int months, List<String> assumptions) {

	public GoalPlan {
		assumptions = List.copyOf(assumptions);
	}

	/** Savings alone (with the assumed return) already reach the target. */
	public boolean onTrack() {
		return monthlyPaise == 0;
	}

}
